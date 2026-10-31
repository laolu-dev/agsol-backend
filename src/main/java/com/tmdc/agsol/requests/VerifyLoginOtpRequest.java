package com.tmdc.agsol.requests;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerifyLoginOtpRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email format")
        String email,
        @NotBlank(message = "OTP code is required")
        @Size(max = 6, message = "Invalid or expired code. Please request a new one.")
        String otpCode
) {
    public VerifyLoginOtpRequest {
        email = EmailAddress.normalize(email);
    }
}
