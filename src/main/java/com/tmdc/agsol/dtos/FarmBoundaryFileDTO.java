package com.tmdc.agsol.dtos;

import java.time.Instant;
import java.util.UUID;

public record FarmBoundaryFileDTO(
        UUID id,
        UUID farmId,
        Long fileSize,
        String fileName,
        String fileType,
        String filePath,
        String contentType,
        String originalFileName,
        Instant uploadedAt) {
}
