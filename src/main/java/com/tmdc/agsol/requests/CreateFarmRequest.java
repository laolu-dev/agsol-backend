package com.tmdc.agsol.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateFarmRequest(
        // Ignored: the farm always belongs to the logged-in farmer. Kept so existing clients still parse.
        UUID farmerId,
        @NotBlank(message = "Farm name is required")
        @Size(max = 100, message = "Farm name must be at most 100 characters")
        String farmName,
        @NotBlank(message = "Farm location is required")
        @Size(max = 100, message = "Farm location must be at most 100 characters")
        String farmLocation
) {
}
