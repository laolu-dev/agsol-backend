package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.*;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.models.FarmerEntity;
import com.tmdc.agsol.services.AuthenticationService;
import com.tmdc.agsol.services.JwtService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthenticationController {
    private final AuthenticationService authenticationService;
    private final JwtService jwtService;

    public AuthenticationController(
            AuthenticationService authenticationService,
            JwtService jwtService
    ) {
        this.authenticationService = authenticationService;
        this.jwtService = jwtService;
    }

    @PostMapping("/sign-up")
    public ResponseEntity<ApiResponse<FarmerEntity>> signUp(@Valid @RequestBody SignUpRequest request) {
        FarmerEntity user = authenticationService.signUp(request);

        ApiResponse<FarmerEntity> response = ApiResponse.<FarmerEntity>builder()
                .status(ApiStatus.SUCCESS)
                .message("User registered successfully. Please check your email for verification code.")
                .data(user)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/verify-email")
    public ResponseEntity<ApiResponse<FarmerEntity>> verifyEmail(@Valid @RequestBody VerifyOtpRequest request) {
        FarmerEntity user = authenticationService.verifyEmail(request);

        ApiResponse<FarmerEntity> response = ApiResponse.<FarmerEntity>builder()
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

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<Void>> sendLoginOTP(@Valid @RequestBody LoginRequest request) {
        authenticationService.sendLoginOtp(request);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Login code sent to your email")
                .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/login/verify")
    public ResponseEntity<ApiResponse<LoginResponse>> verifyLoginOTP(@Valid @RequestBody VerifyOtpRequest request) {
        FarmerEntity user = authenticationService.verifyLoginOtpCode(request);
        LoginResponse loginResponse = new LoginResponse(jwtService.generateToken(user), user);

        ApiResponse<LoginResponse> response = ApiResponse.<LoginResponse>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully logged in.")
                .data(loginResponse)
                .build();

        return ResponseEntity.ok(response);
    }
////
////    @PostMapping("/forgot-password")
////    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
////        try {
////            ApiResponse<Void> response = authenticationService.forgotPassword(request);
////            HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
////                    ? HttpStatus.OK
////                    : HttpStatus.BAD_REQUEST;
////            return ResponseEntity.status(status).body(response);
////        } catch (Exception e) {
////            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
////                    .body(ApiResponse.error("Failed to process forgot password request", e.getMessage()));
////        }
////    }
////
////    @PostMapping("/reset-password")
////    public ResponseEntity<ApiResponse<MyUserEntity>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
////        try {
////            ApiResponse<MyUserEntity> response = authenticationService.resetPassword(request);
////            HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
////                    ? HttpStatus.OK
////                    : HttpStatus.BAD_REQUEST;
////            return ResponseEntity.status(status).body(response);
////        } catch (Exception e) {
////            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
////                    .body(ApiResponse.error("Password reset failed", e.getMessage()));
////        }
////    }
//
//    @GetMapping("/profile")
//    public ResponseEntity<ApiResponse<MyUserEntity>> getUserProfile(@RequestParam String email) {
//        try {
//            ApiResponse<MyUserEntity> response = authenticationService.getUserProfile(email);
//            return ResponseEntity.ok(response);
//        } catch (Exception e) {
//            return ResponseEntity.status(HttpStatus.NOT_FOUND)
//                    .body(ApiResponse.error("User not found", e.getMessage()));
//        }
//    }
//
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
//    @PostMapping("/deactivate")
//    public ResponseEntity<ApiResponse<Void>> deactivateAccount(@RequestParam String email) {
//        try {
//            ApiResponse<Void> response = authenticationService.deactivateAccount(email);
//            return ResponseEntity.ok(response);
//        } catch (Exception e) {
//            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
//                    .body(ApiResponse.error("Failed to deactivate account", e.getMessage()));
//        }
//    }
}