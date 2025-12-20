package com.tmdc.agsol.requests;

import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record CreateFarmRequest(
        @NotBlank(message = "Farmer Id is mandatory")
        UUID farmerId,

        @NotBlank(message = "Farm name is required")
        String farmName,

        @NotBlank(message = "Farm location is required")
        String farmLocation
) {
}
