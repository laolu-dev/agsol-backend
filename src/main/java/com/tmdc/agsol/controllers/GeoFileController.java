package com.tmdc.agsol.controllers;

import com.tmdc.agsol.models.GeoFileEntity;
import com.tmdc.agsol.services.GeoFileService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/farms/{farmId}/geo-files")
public class GeoFileController {
    private final GeoFileService geoFileService;

    public GeoFileController(GeoFileService geoFileService) {
        this.geoFileService = geoFileService;
    }

    @PostMapping("/upload")
    public ResponseEntity<String> uploadFile(
            @PathVariable Long farmId,
            @RequestParam("file") MultipartFile file) {
        try {
            GeoFileEntity savedFile = geoFileService.uploadFile(farmId, file);
            return ResponseEntity.ok("File uploaded successfully. ID: " + savedFile.getId());
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Failed to upload file: " + e.getMessage());
        }
    }

    @GetMapping
    public ResponseEntity<List<GeoFileEntity>> getFilesByFarm(@PathVariable Long farmId) {
        return ResponseEntity.ok(geoFileService.getFilesByFarm(farmId));
    }

    @GetMapping("/{fileId}/download")
    public ResponseEntity<byte[]> downloadFile(
            @PathVariable Long farmId,
            @PathVariable Long fileId) {
        return geoFileService.getFile(fileId)
                .map(file -> ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_DISPOSITION,
                                "attachment; filename=\"" + file.getFilename() + "\"")
                        .header(HttpHeaders.CONTENT_TYPE, "application/octet-stream")
                        .body(file.getFileContent()))
                .orElse(ResponseEntity.notFound().build());
    }
}
