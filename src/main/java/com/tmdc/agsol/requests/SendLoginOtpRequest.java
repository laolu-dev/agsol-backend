package com.tmdc.agsol.requests;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record SendLoginOtpRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email format")
        String email
) {
    public SendLoginOtpRequest {
        email = EmailAddress.normalize(email);
    }
}
