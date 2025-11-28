package com.tmdc.agsol.dtos;

import java.time.Instant;
import java.util.List;

public record FarmerDTO(
        Long id,
        String firstName,
        String surname,
        String email,
        Boolean emailVerified,
        Boolean accountEnabled,
        Instant createdAt,
        List<FarmDTO> farms
) {
}
