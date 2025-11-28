package com.tmdc.agsol.dtos;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FarmerDTO(
        UUID id,
        String firstName,
        String surname,
        String email,
        Boolean emailVerified,
        Boolean accountEnabled,
        Instant createdAt,
        List<FarmDTO> farms
) {
}
