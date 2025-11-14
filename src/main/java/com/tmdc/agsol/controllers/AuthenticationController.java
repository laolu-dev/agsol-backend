package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.enums.ApiResponseStatus;
import com.tmdc.agsol.models.MyUserEntity;
import com.tmdc.agsol.records.LoginRequest;
import com.tmdc.agsol.records.SignUpRequest;
import com.tmdc.agsol.records.VerifyEmailRequest;
import com.tmdc.agsol.services.AuthenticationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthenticationController {
    private AuthenticationService authenticationService;

    @PostMapping("/signup")
    public ResponseEntity<ApiResponse<MyUserEntity>> signUp(@Valid @RequestBody SignUpRequest request) {
        try {
            ApiResponse<MyUserEntity> response = authenticationService.signUp(request);
            HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
                    ? HttpStatus.OK
                    : HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(status).body(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("An error occurred during signup", e.getMessage()));
        }
    }

    @PostMapping("/verify-email")
    public ResponseEntity<ApiResponse<MyUserEntity>> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        try {
            ApiResponse<MyUserEntity> response = authenticationService.verifyEmail(request);
            HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
                    ? HttpStatus.OK
                    : HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(status).body(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error("Verification failed", e.getMessage()));
        }
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<ApiResponse<Void>> resendVerificationOTP(@RequestParam String email) {
        try {
            ApiResponse<Void> response = authenticationService.resendVerificationOTP(email);
            HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
                    ? HttpStatus.OK
                    : HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(status).body(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error("Failed to resend verification code", e.getMessage()));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<Void>> requestLoginOTP(@Valid @RequestBody LoginRequest request) {
        try {
            ApiResponse<Void> response = authenticationService.requestLoginOTP(request);
            HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
                    ? HttpStatus.OK
                    : HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(status).body(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error("Failed to send login code", e.getMessage()));
        }
    }

//    @PostMapping("/login/verify")
//    public ResponseEntity<ApiResponse<MyUserEntity>> verifyLoginOTP(@Valid @RequestBody LoginVerifyRequest request) {
//        try {
//            ApiResponse<MyUserEntity> response = authenticationService.verifyLoginOTP(request);
//            HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
//                    ? HttpStatus.OK
//                    : HttpStatus.BAD_REQUEST;
//            return ResponseEntity.status(status).body(response);
//        } catch (Exception e) {
//            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
//                    .body(ApiResponse.error("Login verification failed", e.getMessage()));
//        }
//    }
//
//    @PostMapping("/forgot-password")
//    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
//        try {
//            ApiResponse<Void> response = authenticationService.forgotPassword(request);
//            HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
//                    ? HttpStatus.OK
//                    : HttpStatus.BAD_REQUEST;
//            return ResponseEntity.status(status).body(response);
//        } catch (Exception e) {
//            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
//                    .body(ApiResponse.error("Failed to process forgot password request", e.getMessage()));
//        }
//    }
//
//    @PostMapping("/reset-password")
//    public ResponseEntity<ApiResponse<MyUserEntity>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
//        try {
//            ApiResponse<MyUserEntity> response = authenticationService.resetPassword(request);
//            HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
//                    ? HttpStatus.OK
//                    : HttpStatus.BAD_REQUEST;
//            return ResponseEntity.status(status).body(response);
//        } catch (Exception e) {
//            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
//                    .body(ApiResponse.error("Password reset failed", e.getMessage()));
//        }
//    }

    @GetMapping("/profile")
    public ResponseEntity<ApiResponse<MyUserEntity>> getUserProfile(@RequestParam String email) {
        try {
            ApiResponse<MyUserEntity> response = authenticationService.getUserProfile(email);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("User not found", e.getMessage()));
        }
    }

    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<MyUserEntity>> updateUserProfile(
            @RequestParam String email,
            @Valid @RequestBody SignUpRequest request) {
        try {
            ApiResponse<MyUserEntity> response = authenticationService.updateUserProfile(email, request);
            HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
                    ? HttpStatus.OK
                    : HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(status).body(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error("Failed to update profile", e.getMessage()));
        }
    }

    @PostMapping("/deactivate")
    public ResponseEntity<ApiResponse<Void>> deactivateAccount(@RequestParam String email) {
        try {
            ApiResponse<Void> response = authenticationService.deactivateAccount(email);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error("Failed to deactivate account", e.getMessage()));
        }
    }
}