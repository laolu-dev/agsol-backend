package com.tmdc.agsol.requests;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignUpRequest(
        @NotBlank(message = "First name is required")
        @Size(max = 100, message = "First name must be at most 100 characters")
        String firstName,
        @NotBlank(message = "Last name is required")
        @Size(max = 100, message = "Last name must be at most 100 characters")
        String lastName,
        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid Email")
        @Size(max = 255, message = "Email must be at most 255 characters")
        String email
) {
    public SignUpRequest {
        email = EmailAddress.normalize(email);
    }
}
