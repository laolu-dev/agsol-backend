package com.tmdc.agsol.dtos;

import jakarta.validation.constraints.NotBlank;

public record UpdateFarmRequest(
        @NotBlank(message = "Location is mandatory")
        String farmName,

        @NotBlank(message = "Location is mandatory")
        String farmLocation
) {
}
