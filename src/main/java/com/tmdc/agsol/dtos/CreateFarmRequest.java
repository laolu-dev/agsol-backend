package com.tmdc.agsol.dtos;

import jakarta.validation.constraints.NotBlank;

public record CreateFarmRequest(
        @NotBlank(message = "Farmer ID is mandatory")
        Long farmerId,

        @NotBlank(message = "Farm name is mandatory")
        String farmName,

        @NotBlank(message = "Location is mandatory")
        String farmLocation
) {
}
