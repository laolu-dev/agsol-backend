package com.tmdc.agsol.requests;

import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record UpdateFarmRequest(
        @NotBlank(message = "Farmer Id is mandatory")
        UUID farmerId,

        @NotBlank(message = "Farm Name is mandatory")
        String farmName,

        @NotBlank(message = "Farm Location is mandatory")
        String farmLocation
) {
}
