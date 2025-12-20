package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.FarmBoundaryFileDTO;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.exception.InternalServerException;
import com.tmdc.agsol.services.FarmBoundaryFileService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries")
public class FarmBoundaryController {
    private final FarmBoundaryFileService service;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<FarmBoundaryFileDTO>> uploadFile(
            @PathVariable UUID farmId,
            @PathVariable UUID farmerId,
            @RequestParam("file") MultipartFile uploadedFile
    ) throws IOException {
        try {
            FarmBoundaryFileDTO file = service.uploadFile(farmId, uploadedFile, farmerId);

            ApiResponse<FarmBoundaryFileDTO> response = ApiResponse.<FarmBoundaryFileDTO>builder()
                    .status(ApiStatus.SUCCESS)
                    .message("File uploaded successfully")
                    .data(file)
                    .build();

            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (Exception e) {
            throw new InternalServerException(e.getMessage());
        }

    }

    @GetMapping("/{fileId}/download")
    public ResponseEntity<ApiResponse<byte[]>> downloadFile(
            @PathVariable UUID farmId,
            @PathVariable UUID farmerId,
            @PathVariable UUID fileId
    ) {

        byte[] fileData = service.downloadFile(farmId, fileId, farmerId);
        FarmBoundaryFileDTO boundary = service.getFileById(fileId, farmerId);

        ApiResponse<byte[]> response = ApiResponse.<byte[]>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully downloaded File!")
                .data(fileData)
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + boundary.originalFileName() + "\"")
                .contentType(MediaType.parseMediaType(boundary.contentType()))
                .body(response);
    }

    @DeleteMapping("/{fileId}")
    public ResponseEntity<ApiResponse<Void>> deleteFile(
            @PathVariable UUID farmId,
            @PathVariable UUID farmerId,
            @PathVariable UUID fileId

    ) {
        service.deleteFile(farmId, fileId, farmerId);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("File deleted successfully")
                .build();

        return ResponseEntity.ok(response);
    }
}
