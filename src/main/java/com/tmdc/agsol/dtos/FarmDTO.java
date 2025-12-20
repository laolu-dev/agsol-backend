package com.tmdc.agsol.dtos;

import com.tmdc.agsol.enums.FarmStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FarmDTO(
        UUID id,
        UUID farmerId,
        String farmName,
        String farmLocation,
        FarmStatus status,
        List<FarmBoundaryFileDTO> files,
        Instant createdAt,
        Instant updatedAt) {
}
