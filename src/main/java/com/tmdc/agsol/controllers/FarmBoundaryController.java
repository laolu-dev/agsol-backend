package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.FarmBoundaryFileDTO;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.requests.BoundaryUploadRequest;
import com.tmdc.agsol.requests.ConfirmBoundaryUploadRequest;
import com.tmdc.agsol.responses.AuthenticatedFarmer;
import com.tmdc.agsol.responses.SignedUrlResponse;
import com.tmdc.agsol.services.FarmBoundaryFileService;
import com.tmdc.agsol.services.FarmBoundaryFileService.DownloadedFile;
import com.tmdc.agsol.services.FarmBoundaryFileService.UploadTarget;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries")
public class FarmBoundaryController {
    private final FarmBoundaryFileService service;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<FarmBoundaryFileDTO>> uploadFile(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID farmId,
            @PathVariable UUID farmerId,
            @RequestParam("file") MultipartFile uploadedFile
    ) throws IOException {
        farmer.requireSelf(farmerId);
        FarmBoundaryFileDTO file = service.uploadFile(farmId, uploadedFile, farmer.id());

        ApiResponse<FarmBoundaryFileDTO> response = ApiResponse.<FarmBoundaryFileDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("File uploaded successfully")
                .data(file)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Direct upload, step 1: returns a signed URL to PUT the file to. Use this instead of the
     * multipart upload for files over 4 MB, which Vercel rejects before they reach the API.
     */
    @PostMapping("/upload-url")
    public ResponseEntity<ApiResponse<SignedUrlResponse>> createUploadUrl(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID farmId,
            @PathVariable UUID farmerId,
            @Valid @RequestBody BoundaryUploadRequest request
    ) {
        farmer.requireSelf(farmerId);
        UploadTarget target = service.prepareDirectUpload(farmId, request.fileName(), farmer.id());

        ApiResponse<SignedUrlResponse> response = ApiResponse.<SignedUrlResponse>builder()
                .status(ApiStatus.SUCCESS)
                .message("Upload the file to this URL with a PUT request, then confirm it")
                .data(new SignedUrlResponse(target.uploadUrl(), target.storagePath()))
                .build();

        return ResponseEntity.ok(response);
    }

    // Direct upload, step 2: checks the uploaded file and records it
    @PostMapping("/confirm")
    public ResponseEntity<ApiResponse<FarmBoundaryFileDTO>> confirmUpload(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID farmId,
            @PathVariable UUID farmerId,
            @Valid @RequestBody ConfirmBoundaryUploadRequest request
    ) {
        farmer.requireSelf(farmerId);
        FarmBoundaryFileDTO file = service.confirmDirectUpload(
                farmId, request.storagePath(), request.fileName(), farmer.id());

        ApiResponse<FarmBoundaryFileDTO> response = ApiResponse.<FarmBoundaryFileDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("File uploaded successfully")
                .data(file)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // A 5-minute URL to download the file straight from storage, for files of any size
    @GetMapping("/{fileId}/download-url")
    public ResponseEntity<ApiResponse<SignedUrlResponse>> createDownloadUrl(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID farmId,
            @PathVariable UUID farmerId,
            @PathVariable UUID fileId
    ) {
        farmer.requireSelf(farmerId);
        String url = service.createDownloadUrl(farmId, fileId, farmer.id());

        ApiResponse<SignedUrlResponse> response = ApiResponse.<SignedUrlResponse>builder()
                .status(ApiStatus.SUCCESS)
                .message("Download link valid for 5 minutes")
                .data(new SignedUrlResponse(url, null))
                .build();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{fileId}/download")
    public ResponseEntity<byte[]> downloadFile(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID farmId,
            @PathVariable UUID farmerId,
            @PathVariable UUID fileId
    ) {
        farmer.requireSelf(farmerId);
        DownloadedFile file = service.downloadFile(farmId, fileId, farmer.id());

        // ContentDisposition encodes the client-supplied name, so it can't break the header
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentLength(file.content().length)
                .contentType(file.contentType() != null
                        ? MediaType.parseMediaType(file.contentType())
                        : MediaType.APPLICATION_OCTET_STREAM)
                .body(file.content());
    }

    @DeleteMapping("/{fileId}")
    public ResponseEntity<ApiResponse<Void>> deleteFile(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID farmId,
            @PathVariable UUID farmerId,
            @PathVariable UUID fileId
    ) {
        farmer.requireSelf(farmerId);
        service.deleteFile(farmId, fileId, farmer.id());

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("File deleted successfully")
                .build();

        return ResponseEntity.ok(response);
    }
}
