package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.models.GeoFileEntity;
import com.tmdc.agsol.services.GeoFileService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/farms/{farmId}/geo-files")
public class GeoFileController {
    private final GeoFileService geoFileService;

    public GeoFileController(GeoFileService geoFileService) {
        this.geoFileService = geoFileService;
    }

    @PostMapping("/upload")
    public ResponseEntity<ApiResponse<GeoFileEntity>> uploadFile(
            @PathVariable Long farmId,
            @RequestParam("file") MultipartFile uploadedFile
    ) {
        try {
            GeoFileEntity file = geoFileService.uploadFile(farmId, uploadedFile);
            ApiResponse<GeoFileEntity> response = ApiResponse.<GeoFileEntity>builder()
                    .status(ApiStatus.SUCCESS)
                    .message("File uploaded successfully")
                    .data(file)
                    .build();

            return ResponseEntity.ok(response);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

//    @GetMapping
//    public ResponseEntity<ApiResponse<List<GeoFileEntity>>> getFilesByFarm(@PathVariable Long farmId) {
//        List<GeoFileEntity> files = geoFileService.getFilesByFarm(farmId);
//        return ResponseEntity.ok(ApiResponse.success("Files retrieved successfully", files));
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
    @DeleteMapping("/{fileId}")
    public ResponseEntity<ApiResponse<Void>> deleteFile(@PathVariable Long fileId) {
        geoFileService.deleteFile(fileId);
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("File deleted successfully")
                .build();

        return ResponseEntity.ok(response);
    }
}
