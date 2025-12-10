package com.tmdc.agsol.dtos;

import java.time.LocalDateTime;
import java.util.UUID;

public record GeoFileDTO(
        UUID id,
        UUID farmId,
        String name,
        String description,
        String fileType,
        String originalFileName,
        Integer featureCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
