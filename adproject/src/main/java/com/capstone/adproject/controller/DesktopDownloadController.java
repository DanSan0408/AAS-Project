package com.capstone.adproject.controller;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.capstone.adproject.service.DesktopInstallerService;

/**
 * Serves self-hosted desktop app installers directly from the IAMS server
 * (no GitHub Releases redirect required).
 */
@RestController
@RequestMapping("/desktop")
public class DesktopDownloadController {

    private final DesktopInstallerService installerService;
    private final String uploadSecret;
    private final String fallbackSecret;

    public DesktopDownloadController(
            DesktopInstallerService installerService,
            @Value("${app.desktop.upload-secret:}") String uploadSecret,
            @Value("${app.ai-service.secret:}") String aiServiceSecret) {
        this.installerService = installerService;
        this.uploadSecret = uploadSecret != null ? uploadSecret.trim() : "";
        this.fallbackSecret = aiServiceSecret != null ? aiServiceSecret.trim() : "";
    }

    private boolean isAuthorizedSecret(String provided) {
        if (provided == null || provided.isBlank()) return false;
        byte[] given = provided.trim().getBytes(StandardCharsets.UTF_8);
        if (!uploadSecret.isEmpty() && MessageDigest.isEqual(uploadSecret.getBytes(StandardCharsets.UTF_8), given)) {
            return true;
        }
        return !fallbackSecret.isEmpty() && MessageDigest.isEqual(fallbackSecret.getBytes(StandardCharsets.UTF_8), given);
    }

    @GetMapping("/download/{os}")
    public ResponseEntity<Resource> download(@PathVariable("os") String os) {
        var fileOpt = installerService.resolveInstaller(os);
        if (fileOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Path file = fileOpt.get();
        String filename = file.getFileName().toString();
        Resource resource = new FileSystemResource(file);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .body(resource);
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> out = new LinkedHashMap<>();
        installerService.statusMap().forEach((os, info) -> out.put(os, Map.of(
                "available", info.available(),
                "filename", info.filename(),
                "sizeBytes", info.sizeBytes(),
                "downloadUrl", "/desktop/download/" + os
        )));
        return out;
    }

    @GetMapping(value = "/latest.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Resource> latestManifest() {
        Path manifest = installerService.resolveLatestJson();
        if (manifest == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(new FileSystemResource(manifest));
    }

    /**
     * Automated CI publish endpoint: GitHub Actions pushes built .dmg/.exe/.AppImage
     * directly to the IAMS server so end users download straight from IAMS with zero manual upload.
     */
    @PostMapping("/internal/upload")
    public ResponseEntity<Map<String, Object>> internalUpload(
            @RequestHeader(value = "X-Desktop-Upload-Secret", required = false) String providedSecret,
            @RequestParam("os") String os,
            @RequestParam("file") MultipartFile file) {
        if (!isAuthorizedSecret(providedSecret)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized"));
        }
        try {
            Path stored = installerService.storeInstaller(os, file);
            return ResponseEntity.ok(Map.of(
                    "ok", true,
                    "os", os,
                    "filename", stored.getFileName().toString(),
                    "downloadUrl", "/desktop/download/" + os
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
