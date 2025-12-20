package com.tmdc.agsol.dtos;

import com.tmdc.agsol.enums.AccountStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FarmerDTO(
        UUID id,
        AccountStatus status,
        String email,
        String firstName,
        String lastName,
        Boolean emailVerified,
        Boolean accountEnabled,
        String imageUrl,
        Instant createdAt,
        List<FarmDTO> farms
) {

}
