package com.tmdc.agsol.requests;

import jakarta.validation.constraints.NotBlank;

public record UpdateFarmRequest(
        @NotBlank(message = "Farm Name is mandatory")
        String farmName,

        @NotBlank(message = "Farm Location is mandatory")
        String farmLocation
) {
}
