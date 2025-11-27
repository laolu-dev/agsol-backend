package com.tmdc.agsol.dtos;

import java.time.LocalDateTime;

public record GeoFileDTO(
        Long id,
        Long farmId,
        String fileName,
        String fileType,
        byte[] fileContent,
        LocalDateTime uploadedAt
) {
}
