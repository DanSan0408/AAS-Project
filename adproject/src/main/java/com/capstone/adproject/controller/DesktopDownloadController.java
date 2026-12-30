package com.capstone.adproject.controller;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.capstone.adproject.service.DesktopInstallerService;

/**
 * Serves self-hosted desktop app installers directly from the IAMS server
 * (no GitHub Releases redirect required).
 */
@RestController
@RequestMapping("/desktop")
public class DesktopDownloadController {

    private final DesktopInstallerService installerService;

    public DesktopDownloadController(DesktopInstallerService installerService) {
        this.installerService = installerService;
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
}
