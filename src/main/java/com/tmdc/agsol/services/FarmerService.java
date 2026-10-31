package com.tmdc.agsol.services;

import com.tmdc.agsol.config.LogMasking;
import com.tmdc.agsol.config.AppHelper;
import com.tmdc.agsol.dtos.FarmerDTO;
import com.tmdc.agsol.enums.AccountStatus;
import com.tmdc.agsol.events.LoginOtpRequested;
import com.tmdc.agsol.events.StoredFilesDeleted;
import com.tmdc.agsol.events.VerificationEmailRequested;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.ResourceAlreadyExistsException;
import com.tmdc.agsol.exception.ValidationException;
import com.tmdc.agsol.models.FarmBoundaryFile;
import com.tmdc.agsol.models.Farmer;
import com.tmdc.agsol.repositories.FarmerRepository;
import com.tmdc.agsol.requests.*;
import com.tmdc.agsol.responses.LoginResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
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
    public FarmerDTO signUp(SignUpRequest request) {
        // Validate email format
        validateEmailFormat(request.email());

        if (repository.existsByEmail(request.email())) {
            log.warn("Signup attempt with existing email: {}", LogMasking.email(request.email()));
            throw new ResourceAlreadyExistsException("Email already exists");
        }

        Farmer user = Farmer.builder()
                .firstName(request.firstName())
                .lastName(request.lastName())
                .email(request.email())
                .build();

        repository.save(user);
        log.info("New user registered: {}", LogMasking.email(user.getEmail()));

        String token = verificationTokenService.generateToken(user);
        String confirmationUrl = generateConfirmationUrl(token);

        eventPublisher.publishEvent(new VerificationEmailRequested(
                request.email(),
                request.firstName(),
                confirmationUrl
        ));

        return helper.mapToFarmerDTO(user);
    }

    /**
     * Sends a new verification email when the account exists and is unverified. Answers the
     * same way in every case, so the endpoint can't be used to find out which emails exist.
     */
    @Transactional
    public void resendVerificationEmail(ResendRequest request) {
        repository.findByEmail(request.email())
                .filter(user -> !user.isEmailVerified())
                .ifPresent(this::sendVerificationEmail);
    }

    // Verify Email
    @Transactional
    public void confirmEmail(String token) {
        // Validate token and get farmer in one call
        Farmer user = verificationTokenService.getFarmerFromToken(token);

        if (user.isEmailVerified()) {
            log.warn("Duplicate email verification attempt for: {}", LogMasking.email(user.getEmail()));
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
        log.info("Email verified for user: {}", LogMasking.email(user.getEmail()));
    }

    /**
     * Emails a login code to an active account. Unknown and disabled accounts get nothing,
     * and unverified accounts get the verification email again; the caller always sees
     * the same response, so the endpoint can't be used to find out which emails exist.
     */
    @Transactional
    public void requestLoginCode(String email) {
        Farmer user = repository.findByEmail(email).orElse(null);

        // Unverified accounts are also disabled until they verify, so only a verified
        // and disabled account counts as deactivated
        if (user == null || (user.isEmailVerified() && !user.isAccountEnabled())) {
            log.info("Login code requested for an unknown or disabled account");
            return;
        }

        if (!user.isEmailVerified()) {
            sendVerificationEmail(user);
            return;
        }

        otpService.generateCode(email).ifPresentOrElse(
                code -> {
                    eventPublisher.publishEvent(new LoginOtpRequested(email, user.getFirstName(), code));
                    log.info("Login code sent to: {}", LogMasking.email(email));
                },
                () -> log.info("Login code for {} requested again within the cooldown; not sent", LogMasking.email(email))
        );
    }

    // Verify Login OTP
    @Transactional
    public LoginResponse verifyOtpCode(VerifyLoginOtpRequest request) {
        Farmer user = repository.findByEmail(request.email())
                .filter(farmer -> farmer.isEmailVerified() && farmer.isAccountEnabled())
                .orElseThrow(() -> new ValidationException(OtpService.INVALID_CODE));

        otpService.verifyCode(request.email(), request.otpCode());

        // Update last login time
        user.setLastLoginAt(Instant.now());

        String jwtToken = jwtService.generateAccessToken(user.getId(), user.getEmail());

        repository.save(user);

        log.info("User {} logged in at: {}", LogMasking.email(user.getEmail()), Instant.now());

        return new LoginResponse(
                jwtToken,
                helper.mapToFarmerDTO(user)
        );
    }

    // Logout: every token issued so far stops working
    @Transactional
    public void logout(UUID id) {
        repository.findById(id).ifPresent(user -> {
            user.setTokensValidAfter(Instant.now());
            repository.save(user);
        });
    }

    // Get User Profile
    @Transactional(readOnly = true)
    public FarmerDTO getUserProfile(UUID id) {
        Farmer user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));

        return helper.mapToFarmerDTO(user);
    }

    //  Update User
    @Transactional
    public FarmerDTO updateUserProfile(UUID id, UpdateFarmerRequest request) {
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

        log.info("Profile updated for user: {}", LogMasking.email(user.getEmail()));
        return helper.mapToFarmerDTO(repository.save(user));
    }


    //  Deactivate Account
    @Transactional
    public void deactivateAccount(UUID id) {
        Farmer user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));

        user.setAccountEnabled(false);
        repository.save(user);

        log.info("Account deactivated: {}", LogMasking.email(user.getEmail()));
    }

    //  Delete Account
    @Transactional
    public void deleteAccount(UUID id) {
        Farmer user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));

        List<String> storedFiles = user.getFarms().stream()
                .flatMap(farm -> farm.getFiles().stream())
                .map(FarmBoundaryFile::getFilePath)
                .toList();

        // verification_tokens references farmer without ON DELETE CASCADE
        verificationTokenService.deleteTokensFor(user);
        otpService.deleteCodesFor(user.getEmail());
        repository.delete(user);
        eventPublisher.publishEvent(new StoredFilesDeleted(storedFiles));

        log.warn("Account deleted: {}", LogMasking.email(user.getEmail()));
    }

    private void validateEmailFormat(String email) {
        if (email == null || !email.matches("^[A-Za-z0-9+_.-]+@(.+)$")) {
            throw new ValidationException("Invalid email format");
        }
    }

    private void sendVerificationEmail(Farmer user) {
        verificationTokenService.generateTokenIfCooledDown(user).ifPresentOrElse(
                token -> eventPublisher.publishEvent(new VerificationEmailRequested(
                        user.getEmail(), user.getFirstName(), generateConfirmationUrl(token))),
                () -> log.info("Verification email for {} requested again within the cooldown; not sent",
                        LogMasking.email(user.getEmail()))
        );
    }


    private String generateConfirmationUrl(String token) {
        return backendBaseUrl + "/auth/confirm-email?token=" + token;
    }
}