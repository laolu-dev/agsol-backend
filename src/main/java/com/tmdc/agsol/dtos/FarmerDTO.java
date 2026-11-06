package com.tmdc.agsol.dtos;

import com.fasterxml.jackson.annotation.JsonInclude;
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
        // Left out when the request asks for includeFarms=false
        @JsonInclude(JsonInclude.Include.NON_NULL)
        List<FarmDTO> farms
) {

}
