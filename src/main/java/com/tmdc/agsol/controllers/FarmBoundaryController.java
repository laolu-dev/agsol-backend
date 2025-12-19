package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.FarmBoundaryDTO;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.exception.InternalServerException;
import com.tmdc.agsol.services.FarmBoundaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/farms/{farmId}/geo-files")
public class FarmBoundaryController {
    private final FarmBoundaryService farmBoundaryService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<FarmBoundaryDTO>> uploadFile(
            @PathVariable UUID farmId,
            @RequestParam("file") MultipartFile uploadedFile
    ) throws IOException {
        try {
            FarmBoundaryDTO file = farmBoundaryService.uploadFile(farmId, uploadedFile);

            ApiResponse<FarmBoundaryDTO> response = ApiResponse.<FarmBoundaryDTO>builder()
                    .status(ApiStatus.SUCCESS)
                    .message("File uploaded successfully")
                    .data(file)
                    .build();

            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (Exception e) {
            throw new InternalServerException(e.getMessage());
        }

    }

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
    public ResponseEntity<ApiResponse<Void>> deleteFile(
            @PathVariable UUID farmId,
            @PathVariable UUID fileId
    ) {
        farmBoundaryService.deleteFile(farmId, fileId);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("File deleted successfully")
                .build();

        return ResponseEntity.ok(response);
    }
}
