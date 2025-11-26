package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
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

//    @PostMapping("/upload")
//    public ResponseEntity<ApiResponse<GeoFileEntity>> uploadFile(
//            @PathVariable Long farmId,
//            @RequestParam("file") MultipartFile file) {
//        try {
//            GeoFileEntity savedFile = geoFileService.uploadFile(farmId, file);
//            return ResponseEntity.ok(ApiResponse.success("File uploaded successfully", savedFile));
//        } catch (IOException e) {
//            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
//                    .body(ApiResponse.error("Failed to upload file", e.getMessage()));
//        } catch (RuntimeException e) {
//            return ResponseEntity.status(HttpStatus.NOT_FOUND)
//                    .body(ApiResponse.error("Farm not found", e.getMessage()));
//        }
//    }
//
//    @GetMapping
//    public ResponseEntity<ApiResponse<List<GeoFileEntity>>> getFilesByFarm(@PathVariable Long farmId) {
//        List<GeoFileEntity> files = geoFileService.getFilesByFarm(farmId);
//        return ResponseEntity.ok(ApiResponse.success("Files retrieved successfully", files));
//    }

//    @GetMapping("/{fileId}")
//    public ResponseEntity<ApiResponse<GeoFileEntity>> getFile(
//            @PathVariable Long farmId,
//            @PathVariable Long fileId) {
//        return geoFileService.getFile(fileId)
//                .map(file -> ResponseEntity.ok(ApiResponse.success("File retrieved successfully", file)))
//                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
//                        .body(ApiResponse.error("File not found")));
//    }

//    @GetMapping("/{fileId}/download")
//    public ResponseEntity<?> downloadFile(
//            @PathVariable Long farmId,
//            @PathVariable Long fileId) {
//        return geoFileService.getFile(fileId)
//                .map(file -> ResponseEntity.ok()
//                        .header(HttpHeaders.CONTENT_DISPOSITION,
//                                "attachment; filename=\"" + file.getFilename() + "\"")
//                        .header(HttpHeaders.CONTENT_TYPE, "application/octet-stream")
//                        .body(file.getFileContent()))
//                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
//                        .body(ApiResponse.error("File not found")));
//    }
//
//    @DeleteMapping("/{fileId}")
//    public ResponseEntity<ApiResponse<Void>> deleteFile(
//            @PathVariable Long farmId,
//            @PathVariable Long fileId) {
//        try {
//            geoFileService.deleteFile(fileId);
//            return ResponseEntity.ok(ApiResponse.success("File deleted successfully"));
//        } catch (Exception e) {
//            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
//                    .body(ApiResponse.error("Failed to delete file", e.getMessage()));
//        }
//    }
}
