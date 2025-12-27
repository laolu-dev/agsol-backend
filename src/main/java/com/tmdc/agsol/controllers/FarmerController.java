package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.FarmerDTO;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.requests.*;
import com.tmdc.agsol.responses.AuthenticatedFarmer;
import com.tmdc.agsol.responses.LoginResponse;
import com.tmdc.agsol.services.FarmerService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.Duration;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
public class FarmerController {
    private final FarmerService farmerService;

    @Value("${app.frontend.base-url}")
    private String frontendBaseUrl;

    @PostMapping("/sign-up")
    public ResponseEntity<ApiResponse<FarmerDTO>> signUp(@RequestBody SignUpRequest request) {
        FarmerDTO user = farmerService.signUp(request);

        ApiResponse<FarmerDTO> response = ApiResponse.<FarmerDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("User registered successfully. Please verify your email address.")
                .data(user)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/confirm-email")
    public ResponseEntity<Void> confirmEmail(@RequestParam String token) {
        farmerService.confirmEmail(token);

        URI redirectUri = URI.create(
                frontendBaseUrl + "/#/verify-email?status=" + true
        );

        return ResponseEntity.status(HttpStatus.FOUND) // 302
                .location(redirectUri)
                .build();
    }

    @PostMapping("/resend-code")
    public ResponseEntity<ApiResponse<Void>> resendLoginCode(@RequestBody ResendRequest request) {
        farmerService.resendLoginOtp(request);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Resent Login code. Check your email.")
                .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/resend-verification-email")
    public ResponseEntity<ApiResponse<Void>> resendVerificationEmail(@RequestBody ResendRequest request) {
        farmerService.resendVerificationEmail(request);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Resent verification email.")
                .build();

        return ResponseEntity.ok(response);
    }


    @PostMapping("/login/otp")
    public ResponseEntity<ApiResponse<Void>> sendLoginOtp(@RequestBody SendLoginOtpRequest request) {
        farmerService.sendOtpCode(request);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Login code sent to your email")
                .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/login/otp/verify")
    public ResponseEntity<ApiResponse<FarmerDTO>> verifyLoginOTP(@RequestBody VerifyLoginOtpRequest request) {
        LoginResponse responseData = farmerService.verifyOtpCode(request);

        ResponseCookie cookie = ResponseCookie.from("ACCESS_TOKEN", responseData.jwtToken())
                .httpOnly(true)
                .secure(true)
                .sameSite("None") // or "Strict"
                .path("/")
                // TODO: Increase the duration to 7 days
                .maxAge(Duration.ofHours(1))
                .build();

        ApiResponse<FarmerDTO> response = ApiResponse.<FarmerDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully logged in.")
                .data(responseData.user())
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(response);
    }


    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(HttpServletResponse response) {

        ResponseCookie deleteCookie = ResponseCookie.from("ACCESS_TOKEN", "")
                .httpOnly(true)
                .secure(true)
                .path("/")
                .sameSite("None")
                .maxAge(0)
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, deleteCookie.toString());
        return ResponseEntity.noContent().build();
    }


    @GetMapping("/profile/{id}")
    public ResponseEntity<ApiResponse<FarmerDTO>> getUserProfile(@PathVariable UUID id) {
        FarmerDTO user = farmerService.getUserProfile(id);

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
        FarmerDTO user = farmerService.updateUserProfile(id, request);

        ApiResponse<FarmerDTO> response = ApiResponse.<FarmerDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully updated user.")
                .data(user)
                .build();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<AuthenticatedFarmer>> me(Authentication authentication) {
        AuthenticatedFarmer user = (AuthenticatedFarmer) authentication.getPrincipal();

        ApiResponse<AuthenticatedFarmer> response = ApiResponse.<AuthenticatedFarmer>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully fetched authentication")
                .data(user)
                .build();

        return ResponseEntity.ok(response);
    }

    @PatchMapping("/profile/{id}")
    public ResponseEntity<ApiResponse<Void>> deactivateAccount(@PathVariable UUID id) {
        farmerService.deactivateAccount(id);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully deactivated account.")
                .build();

        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/profile/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteUser(@PathVariable UUID id) {
        farmerService.deleteAccount(id);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully deleted account.")
                .build();

        return ResponseEntity.ok(response);
    }

}