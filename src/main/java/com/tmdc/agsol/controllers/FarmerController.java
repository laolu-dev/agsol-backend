package com.tmdc.agsol.controllers;

import com.tmdc.agsol.config.JwtProperties;
import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.FarmerDTO;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.exception.ApiException;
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
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.Duration;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
public class FarmerController {
    private static final String LOGIN_CODE_SENT =
            "If an account exists for this email, a login code is on its way.";

    private final FarmerService farmerService;
    private final JwtProperties jwtProperties;

    @Value("${app.frontend.base-url}")
    private String frontendBaseUrl;

    @PostMapping("/sign-up")
    public ResponseEntity<ApiResponse<FarmerDTO>> signUp(@Valid @RequestBody SignUpRequest request) {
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
        // The user arrives from an email link, so always land them on the frontend
        boolean confirmed;
        try {
            farmerService.confirmEmail(token);
            confirmed = true;
        } catch (ApiException e) {
            confirmed = false;
        }

        URI redirectUri = URI.create(
                frontendBaseUrl + "/#/verify-email?status=" + confirmed
        );

        return ResponseEntity.status(HttpStatus.FOUND) // 302
                .location(redirectUri)
                .build();
    }

    @PostMapping("/resend-code")
    public ResponseEntity<ApiResponse<Void>> resendLoginCode(@Valid @RequestBody ResendRequest request) {
        farmerService.requestLoginCode(request.email());

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message(LOGIN_CODE_SENT)
                .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/resend-verification-email")
    public ResponseEntity<ApiResponse<Void>> resendVerificationEmail(@Valid @RequestBody ResendRequest request) {
        farmerService.resendVerificationEmail(request);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("If the account exists and isn't verified yet, a new verification email is on its way.")
                .build();

        return ResponseEntity.ok(response);
    }


    @PostMapping("/login/otp")
    public ResponseEntity<ApiResponse<Void>> sendLoginOtp(@Valid @RequestBody SendLoginOtpRequest request) {
        farmerService.requestLoginCode(request.email());

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message(LOGIN_CODE_SENT)
                .build();

        return ResponseEntity.ok(response);
    }

    /**
     * includeFarms=false leaves out the farmer's farms and their files, which login and profile
     * screens rarely need and which cost several queries to load. Defaults to true so existing
     * clients keep the old response; the farms list endpoint pages them instead.
     */
    @PostMapping("/login/otp/verify")
    public ResponseEntity<ApiResponse<FarmerDTO>> verifyLoginOTP(
            @Valid @RequestBody VerifyLoginOtpRequest request,
            @RequestParam(defaultValue = "true") boolean includeFarms
    ) {
        LoginResponse responseData = farmerService.verifyOtpCode(request, includeFarms);

        ResponseCookie cookie = ResponseCookie.from("ACCESS_TOKEN", responseData.jwtToken())
                .httpOnly(true)
                .secure(true)
                .sameSite("None") // or "Strict"
                .path("/")
                // Same lifetime as the token inside it (JWT_EXPIRATION_HOURS)
                .maxAge(Duration.ofHours(jwtProperties.getExpirationTime()))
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


    // "/auth/logout" (resolving to /api/v1/auth/auth/logout) is the old path, kept for existing clients
    @PostMapping({"/logout", "/auth/logout"})
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            HttpServletResponse response
    ) {
        farmerService.logout(farmer.id());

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
    public ResponseEntity<ApiResponse<FarmerDTO>> getUserProfile(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "true") boolean includeFarms
    ) {
        farmer.requireSelf(id);
        FarmerDTO user = farmerService.getUserProfile(id, includeFarms);

        ApiResponse<FarmerDTO> response = ApiResponse.<FarmerDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully fetched user.")
                .data(user)
                .build();

        return ResponseEntity.ok(response);
    }

    @PutMapping("/profile/{id}")
    public ResponseEntity<ApiResponse<FarmerDTO>> updateUser(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateFarmerRequest request,
            @RequestParam(defaultValue = "true") boolean includeFarms
    ) {
        farmer.requireSelf(id);
        FarmerDTO user = farmerService.updateUserProfile(id, request, includeFarms);

        ApiResponse<FarmerDTO> response = ApiResponse.<FarmerDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully updated user.")
                .data(user)
                .build();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<AuthenticatedFarmer>> me(@AuthenticationPrincipal AuthenticatedFarmer user) {
        ApiResponse<AuthenticatedFarmer> response = ApiResponse.<AuthenticatedFarmer>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully fetched authentication")
                .data(user)
                .build();

        return ResponseEntity.ok(response);
    }

    @PatchMapping("/profile/{id}")
    public ResponseEntity<ApiResponse<Void>> deactivateAccount(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID id
    ) {
        farmer.requireSelf(id);
        farmerService.deactivateAccount(id);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully deactivated account.")
                .build();

        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/profile/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteUser(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID id
    ) {
        farmer.requireSelf(id);
        farmerService.deleteAccount(id);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully deleted account.")
                .build();

        return ResponseEntity.ok(response);
    }

}