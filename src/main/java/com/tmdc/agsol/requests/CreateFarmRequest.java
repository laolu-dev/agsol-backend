package com.tmdc.agsol.requests;

import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record CreateFarmRequest(
        @NotBlank(message = "FarmerId is required")
        UUID farmerId,

        @NotBlank(message = "Farm name is required")
        String farmName,

        @NotBlank(message = "Location is required")
        String farmLocation
) {
}
