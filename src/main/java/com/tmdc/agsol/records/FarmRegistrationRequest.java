package com.tmdc.agsol.records;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FarmRegistrationRequest(
        @NotBlank(message = "Farm name is required")
        @Size(min = 2, max = 100)
        String name,

        @NotBlank(message = "Location is required")
        @Size(min = 2, max = 100)
        String location
) {
}
