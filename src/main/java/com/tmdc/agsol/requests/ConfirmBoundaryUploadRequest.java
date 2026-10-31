package com.tmdc.agsol.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfirmBoundaryUploadRequest(
        @NotBlank(message = "Storage path is required")
        @Size(max = 500, message = "Invalid upload path")
        String storagePath,
        @NotBlank(message = "File name is required")
        @Size(max = 255, message = "File name must be at most 255 characters")
        String fileName
) {
}
