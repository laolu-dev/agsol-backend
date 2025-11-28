package com.tmdc.agsol.dtos;

import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record CreateFarmRequest(
        @NotBlank(message = "Farmer ID is mandatory")
        UUID farmerId,

        @NotBlank(message = "Farm name is mandatory")
        String farmName,

        @NotBlank(message = "Location is mandatory")
        String farmLocation
) {
}
