package com.capstone.adproject.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Manages self-hosted desktop app installers (.dmg for macOS, .exe/.msi for Windows,
 * .AppImage/.deb for Linux) stored on the server's persistent uploads volume.
 */
@Service
public class DesktopInstallerService {

    private static final Map<String, Set<String>> ALLOWED_EXTS = Map.of(
            "mac", Set.of(".dmg"),
            "win", Set.of(".exe", ".msi"),
            "linux", Set.of(".appimage", ".deb")
    );

    private static final Map<String, String> CANONICAL_NAMES = Map.of(
            "mac", "IAMS-macOS.dmg",
            "win", "IAMS-Windows-Setup.exe",
            "linux", "IAMS-Linux.AppImage"
    );

    private final Path storageDir;

    public DesktopInstallerService(
            @Value("${app.desktop.downloads-dir:./uploads/desktop}") String downloadsDir) {
        this.storageDir = Paths.get(downloadsDir).toAbsolutePath().normalize();
    }

    public record InstallerInfo(String os, String filename, long sizeBytes, boolean available) {
        public String sizeMbText() {
            return String.format(Locale.ROOT, "%.1f MB", sizeBytes / 1048576.0);
        }
    }

    public Optional<Path> resolveInstaller(String osKey) {
        String key = normalizeOs(osKey);
        if (key == null || !Files.isDirectory(storageDir)) {
            return Optional.empty();
        }
        Set<String> exts = ALLOWED_EXTS.get(key);
        Path preferred = storageDir.resolve(CANONICAL_NAMES.get(key)).normalize();
        if (preferred.startsWith(storageDir) && Files.isRegularFile(preferred)) {
            return Optional.of(preferred);
        }
        try (var stream = Files.list(storageDir)) {
            return stream
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return exts.stream().anyMatch(name::endsWith);
                    })
                    .findFirst();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    public Path storeInstaller(String osKey, MultipartFile file) throws IOException {
        String key = normalizeOs(osKey);
        if (key == null) {
            throw new IllegalArgumentException("Unsupported platform. Use mac, win, or linux.");
        }
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select an installer file to upload.");
        }
        String original = file.getOriginalFilename() != null ? file.getOriginalFilename().trim() : "";
        String lower = original.toLowerCase(Locale.ROOT);
        Set<String> exts = ALLOWED_EXTS.get(key);
        String matchedExt = exts.stream().filter(lower::endsWith).findFirst().orElse(null);
        if (matchedExt == null) {
            throw new IllegalArgumentException("Invalid file type for " + key + ". Allowed: " + String.join(", ", exts));
        }

        Files.createDirectories(storageDir);
        // Remove previous installer files for this OS so only the latest exists
        try (var stream = Files.list(storageDir)) {
            for (Path existing : stream.filter(Files::isRegularFile).toList()) {
                String name = existing.getFileName().toString().toLowerCase(Locale.ROOT);
                if (exts.stream().anyMatch(name::endsWith)) {
                    Files.deleteIfExists(existing);
                }
            }
        }

        String targetFilename = switch (key) {
            case "mac" -> "IAMS-macOS.dmg";
            case "win" -> matchedExt.equals(".msi") ? "IAMS-Windows-Setup.msi" : "IAMS-Windows-Setup.exe";
            case "linux" -> matchedExt.equals(".deb") ? "IAMS-Linux.deb" : "IAMS-Linux.AppImage";
            default -> throw new IllegalArgumentException("Unsupported platform.");
        };

        Path target = storageDir.resolve(targetFilename).normalize();
        if (!target.startsWith(storageDir)) {
            throw new IllegalArgumentException("Invalid target path.");
        }
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return target;
    }

    public Path resolveLatestJson() {
        Path p = storageDir.resolve("latest.json").normalize();
        return p.startsWith(storageDir) && Files.isRegularFile(p) ? p : null;
    }

    public Map<String, InstallerInfo> statusMap() {
        Map<String, InstallerInfo> map = new LinkedHashMap<>();
        for (String key : new String[]{"mac", "win", "linux"}) {
            Optional<Path> path = resolveInstaller(key);
            if (path.isPresent()) {
                long size = 0L;
                try { size = Files.size(path.get()); } catch (IOException ignored) {}
                map.put(key, new InstallerInfo(key, path.get().getFileName().toString(), size, true));
            } else {
                map.put(key, new InstallerInfo(key, CANONICAL_NAMES.get(key), 0L, false));
            }
        }
        return map;
    }

    private String normalizeOs(String os) {
        if (os == null) return null;
        return switch (os.trim().toLowerCase(Locale.ROOT)) {
            case "mac", "macos", "darwin" -> "mac";
            case "win", "windows" -> "win";
            case "linux" -> "linux";
            default -> null;
        };
    }
}
