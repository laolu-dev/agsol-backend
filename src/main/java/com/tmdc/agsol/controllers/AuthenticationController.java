package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.*;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.services.AuthenticationService;
import com.tmdc.agsol.services.JwtService;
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
    private final JwtService jwtService;

    @PostMapping("/sign-up")
    public ResponseEntity<ApiResponse<FarmerDTO>> signUp(@Valid @RequestBody SignUpRequest request) {
        FarmerDTO user = authenticationService.signUp(request);

        ApiResponse<FarmerDTO> response = ApiResponse.<FarmerDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("User registered successfully. Please check your email for verification code.")
                .data(user)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/verify-email")
    public ResponseEntity<ApiResponse<FarmerDTO>> verifyEmail(@Valid @RequestBody VerifyOtpRequest request) {
        FarmerDTO user = authenticationService.verifyEmail(request);

        ApiResponse<FarmerDTO> response = ApiResponse.<FarmerDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Email verified successfully. You can now login.")
                .data(user)
                .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/resend-code")
    public ResponseEntity<ApiResponse<Void>> resendVerificationOTP(@Valid @RequestBody ResendCodeRequest request) {
        authenticationService.resendVerificationOTP(request);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Resent verification code. Check your email.")
                .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/login/otp")
    public ResponseEntity<ApiResponse<Void>> sendLoginOTP(@Valid @RequestBody LoginRequest request) {
        authenticationService.sendLoginOtp(request);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Login code sent to your email")
                .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/login/otp/verify")
    public ResponseEntity<ApiResponse<LoginResponse>> verifyLoginOTP(@Valid @RequestBody VerifyOtpRequest request) {
        FarmerDTO user = authenticationService.verifyLoginOtpCode(request);

        LoginResponse loginResponse = new LoginResponse(
                jwtService.generateToken(
                        user.id(),
                        user.email(),
                        user.emailVerified(),
                        user.accountEnabled()
                ),
                user
        );

        ApiResponse<LoginResponse> response = ApiResponse.<LoginResponse>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully logged in.")
                .data(loginResponse)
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

    //    @PutMapping("/profile")
//    public ResponseEntity<ApiResponse<MyUserEntity>> updateUserProfile(
//            @RequestParam String email,
//            @Valid @RequestBody SignUpRequest request) {
//        try {
//            ApiResponse<MyUserEntity> response = authenticationService.updateUserProfile(email, request);
//            HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
//                    ? HttpStatus.OK
//                    : HttpStatus.BAD_REQUEST;
//            return ResponseEntity.status(status).body(response);
//        } catch (Exception e) {
//            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
//                    .body(ApiResponse.error("Failed to update profile", e.getMessage()));
//        }
//    }
//
    @DeleteMapping("/profile/{id}")
    public ResponseEntity<ApiResponse<Void>> deactivateAccount(@PathVariable UUID id) {
        authenticationService.deactivateAccount(id);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully deactivated account.")
                .build();

        return ResponseEntity.ok(response);
    }
}