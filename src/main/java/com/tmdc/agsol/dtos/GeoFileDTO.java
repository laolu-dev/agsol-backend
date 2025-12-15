package com.tmdc.agsol.dtos;

import java.time.Instant;
import java.util.UUID;

public record GeoFileDTO(
        UUID id,
        UUID farmId,
        String name,
        String fileType,
        String originalFileName,
        Instant createdAt) {
}
