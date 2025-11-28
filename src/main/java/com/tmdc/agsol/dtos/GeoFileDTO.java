package com.tmdc.agsol.dtos;

import java.time.LocalDateTime;
import java.util.UUID;

public record GeoFileDTO(
        UUID id,
        String fileName,
        String fileType,
        byte[] fileContent,
        LocalDateTime uploadedAt
) {
}
