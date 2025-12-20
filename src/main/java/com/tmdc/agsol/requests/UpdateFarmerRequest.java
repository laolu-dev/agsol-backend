package com.tmdc.agsol.requests;

import jakarta.validation.constraints.NotBlank;

public record UpdateFarmerRequest(
        @NotBlank(message = "Farm name is required")
        String firstName,

        @NotBlank(message = "Farm name is required")
        String lastName,

        String imageUrl
) {
}
