package com.tmdc.agsol.dtos;

import java.time.Instant;
import java.util.UUID;

public record FarmBoundaryDTO(
        UUID id,
        UUID farmId,
        String fileName,
        String fileType,
        String filePath,
        String originalFileName,
        Instant uploadedAt
) {
}
