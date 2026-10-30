package com.tmdc.agsol.services;

import com.tmdc.agsol.config.AppHelper;
import com.tmdc.agsol.dtos.FarmerDTO;
import com.tmdc.agsol.enums.AccountStatus;
import com.tmdc.agsol.events.LoginOtpRequested;
import com.tmdc.agsol.events.VerificationEmailRequested;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.ResourceAlreadyExistsException;
import com.tmdc.agsol.exception.UnauthorizedException;
import com.tmdc.agsol.exception.ValidationException;
import com.tmdc.agsol.models.Farmer;
import com.tmdc.agsol.repositories.FarmerRepository;
import com.tmdc.agsol.requests.*;
import com.tmdc.agsol.responses.LoginResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class FarmerService {
    private final OtpService otpService;
    private final JwtService jwtService;
    private final ApplicationEventPublisher eventPublisher;
    private final VerificationTokenService verificationTokenService;
    private final FarmerRepository repository;
    private final AppHelper helper;

    @Value("${app.backend.base-url}")
    private String backendBaseUrl;

    // Sign Up
    @Transactional
    public FarmerDTO signUp(@Valid SignUpRequest request) {
        // Validate email format
        validateEmailFormat(request.email());

        if (repository.existsByEmail(request.email())) {
            log.warn("Signup attempt with existing email: {}", request.email());
            throw new ResourceAlreadyExistsException("Email already exists");
        }

        Farmer user = Farmer.builder()
                .firstName(request.firstName())
                .lastName(request.lastName())
                .email(request.email())
                .build();

        repository.save(user);
        log.info("New user registered: {}", user.getEmail());

        String token = verificationTokenService.generateToken(user);
        String confirmationUrl = generateConfirmationUrl(token);

        eventPublisher.publishEvent(new VerificationEmailRequested(
                request.email(),
                request.firstName(),
                confirmationUrl
        ));

        return helper.mapToFarmerDTO(user);
    }

    @Transactional
    public void resendVerificationEmail(@Valid ResendRequest request) {
        Farmer user = repository.findByEmail(request.email())
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (user.isEmailVerified()) {
            throw new ValidationException("Email already verified");
        }

        String token = verificationTokenService.generateToken(user);
        String confirmationUrl = generateConfirmationUrl(token);

        eventPublisher.publishEvent(new VerificationEmailRequested(request.email(), user.getFirstName(), confirmationUrl));
    }

    // Verify Email
    @Transactional
    public void confirmEmail(String token) {
        // Validate token and get farmer in one call
        Farmer user = verificationTokenService.getFarmerFromToken(token);

        if (user.isEmailVerified()) {
            log.warn("Duplicate email verification attempt for: {}", user.getEmail());
            throw new ValidationException("Email already verified");
        }

        // Mark token as used.
        verificationTokenService.confirmToken(token);

        // Mark user's email as verified and activate user account
        user.setEmailVerified(true);
        user.setAccountEnabled(true);
        user.setEmailVerifiedAt(Instant.now());
        user.setStatus(AccountStatus.ACTIVE);

        repository.save(user);
        log.info("Email verified for user: {}", user.getEmail());
    }

    // Request Login OTP
    @Transactional
    public void sendOtpCode(@Valid SendLoginOtpRequest request) {
        Farmer user = validateUserForOtpLogin(request.email());

        String otpCode = otpService.generateCode(request.email()).getOtpCode();

        eventPublisher.publishEvent(new LoginOtpRequested(request.email(), user.getFirstName(), otpCode));
        log.info("Login OTP sent to: {}", request.email());
    }

    // Resend Verification OTP
    @Transactional
    public void resendLoginOtp(@Valid ResendRequest request) {
        Farmer user = validateUserForOtpLogin(request.email());

        String otpCode = otpService.generateCode(request.email()).getOtpCode();

        eventPublisher.publishEvent(new LoginOtpRequested(request.email(), user.getFirstName(), otpCode));
        log.info("Login OTP resent to: {}", request.email());
    }


    // Verify Login OTP
    @Transactional
    public LoginResponse verifyOtpCode(@Valid VerifyLoginOtpRequest request) {
        Farmer user = repository.findByEmail(request.email())
                .orElseThrow(() -> new NotFoundException("User not found"));

        otpService.verifyCode(request.email(), request.otpCode());

        // Update last login time
        user.setLastLoginAt(Instant.now());

        String jwtToken = jwtService.generateAccessToken(user.getId(), user.getEmail());

        repository.save(user);

        log.info("User {} logged in at: {}", user.getEmail(), Instant.now());

        return new LoginResponse(
                jwtToken,
                helper.mapToFarmerDTO(user)
        );
    }


    // Get User Profile
    public FarmerDTO getUserProfile(UUID id) {
        Farmer user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));

        return helper.mapToFarmerDTO(user);
    }

    //  Update User
    @Transactional
    public FarmerDTO updateUserProfile(UUID id, @Valid UpdateFarmerRequest request) {
        Farmer user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));

        // Update fields
        if (request.firstName() != null) {
            user.setFirstName(request.firstName());
        }
        if (request.lastName() != null) {
            user.setLastName(request.lastName());
        }
        // Add other fields as needed

        log.info("Profile updated for user: {}", user.getEmail());
        return helper.mapToFarmerDTO(repository.save(user));
    }


    //  Deactivate Account
    @Transactional
    public void deactivateAccount(UUID id) {
        Farmer user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));

        user.setAccountEnabled(false);
        repository.save(user);

        log.info("Account deactivated: {}", user.getEmail());
    }

    //  Delete Account
    @Transactional
    public void deleteAccount(UUID id) {
        Farmer user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));

        repository.delete(user);
        log.warn("Account deleted: {}", user.getEmail());
    }

    private void validateEmailFormat(String email) {
        if (email == null || !email.matches("^[A-Za-z0-9+_.-]+@(.+)$")) {
            throw new ValidationException("Invalid email format");
        }
    }

    private Farmer validateUserForOtpLogin(String email) {
        Farmer user = repository.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (!user.isEmailVerified())
            throw new UnauthorizedException("Please verify your email first");

        if (!user.isAccountEnabled())
            throw new UnauthorizedException("Account is deactivated. Please contact support.");

        return user;
    }


    private String generateConfirmationUrl(String token) {
        return backendBaseUrl + "/auth/confirm-email?token=" + token;
    }
}