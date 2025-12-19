package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.FarmerDTO;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.requests.*;
import com.tmdc.agsol.responses.LoginResponse;
import com.tmdc.agsol.services.AuthenticationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
public class AuthenticationController {
    private final AuthenticationService authenticationService;

    @PostMapping("/sign-up")
    public ResponseEntity<ApiResponse<FarmerDTO>> signUp(@RequestBody SignUpRequest request) {
        FarmerDTO user = authenticationService.signUp(request);

        ApiResponse<FarmerDTO> response = ApiResponse.<FarmerDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("User registered successfully. Please verify your email address.")
                .data(user)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/confirm-email")
    public ResponseEntity<ApiResponse<FarmerDTO>> confirmEmail(@RequestParam String token) {
        FarmerDTO user = authenticationService.confirmEmail(token);

        ApiResponse<FarmerDTO> response = ApiResponse.<FarmerDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Email verified successfully. You can now login.")
                .data(user)
                .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/resend-code")
    public ResponseEntity<ApiResponse<Void>> resendLoginCode(@RequestBody ResendRequest request) {
        authenticationService.resendLoginOtp(request);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Resent Login code. Check your email.")
                .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/resend-verification-email")
    public ResponseEntity<ApiResponse<Void>> resendVerificationEmail(@Valid @RequestBody ResendRequest request) {
        authenticationService.resendVerificationEmail(request);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Resent verification email.")
                .build();

        return ResponseEntity.ok(response);
    }


    @PostMapping("/login/otp")
    public ResponseEntity<ApiResponse<Void>> sendLoginOtp(@RequestBody SendLoginOtpRequest request) {
        authenticationService.sendOtpCode(request);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Login code sent to your email")
                .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/login/otp/verify")
    public ResponseEntity<ApiResponse<LoginResponse>> verifyLoginOTP(@RequestBody VerifyLoginOtpRequest request) {
        LoginResponse responseData = authenticationService.verifyOtpCode(request);

        ApiResponse<LoginResponse> response = ApiResponse.<LoginResponse>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully logged in.")
                .data(responseData)
                .build();

        return ResponseEntity.ok(response);
    }


    @GetMapping("/profile/{id}")
    public ResponseEntity<ApiResponse<FarmerDTO>> getUserProfile(@PathVariable UUID id) {
        FarmerDTO user = authenticationService.getUserProfile(id);

        ApiResponse<FarmerDTO> response = ApiResponse.<FarmerDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully fetched user.")
                .data(user)
                .build();

        return ResponseEntity.ok(response);
    }

    @PutMapping("/profile/{id}")
    public ResponseEntity<ApiResponse<FarmerDTO>> updateUser(
            @PathVariable UUID id,
            @Valid UpdateFarmerRequest request
    ) {
        FarmerDTO user = authenticationService.updateUserProfile(id, request);

        ApiResponse<FarmerDTO> response = ApiResponse.<FarmerDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully updated user.")
                .data(user)
                .build();

        return ResponseEntity.ok(response);
    }

    @PatchMapping("/profile/{id}")
    public ResponseEntity<ApiResponse<Void>> deactivateAccount(@PathVariable UUID id) {
        authenticationService.deactivateAccount(id);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully deactivated account.")
                .build();

        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/profile/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteUser(@PathVariable UUID id) {
        authenticationService.deleteAccount(id);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully deleted account.")
                .build();

        return ResponseEntity.ok(response);
    }
}