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
import com.tmdc.agsol.models.Farmer;
import com.tmdc.agsol.repositories.FarmBoundaryRepository;
import com.tmdc.agsol.repositories.FarmRepository;
import com.tmdc.agsol.repositories.FarmerRepository;
import com.tmdc.agsol.requests.*;
import com.tmdc.agsol.responses.LoginResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Methods that send email or delete stored files do their database work in a transaction
 * first and publish the event once it has committed. The listeners then run with no
 * database connection checked out; with only a few connections per instance, a slow
 * email provider would otherwise hold up every other request.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FarmerService {
    private final OtpService otpService;
    private final JwtService jwtService;
    private final ApplicationEventPublisher eventPublisher;
    private final VerificationTokenService verificationTokenService;
    private final FarmerRepository repository;
    private final FarmRepository farmRepository;
    private final FarmBoundaryRepository boundaryRepository;
    private final AppHelper helper;
    private final TransactionTemplate transaction;

    @Value("${app.backend.base-url}")
    private String backendBaseUrl;

    private record SignedUp(FarmerDTO user, VerificationEmailRequested email) {
    }

    // Sign Up
    public FarmerDTO signUp(SignUpRequest request) {
        // Validate email format
        validateEmailFormat(request.email());

        SignedUp signedUp = transaction.execute(status -> {
            if (repository.existsByEmail(request.email())) {
                log.warn("Signup attempt with existing email: {}", LogMasking.email(request.email()));
                throw new ResourceAlreadyExistsException("Email already exists");
            }

            Farmer user = Farmer.builder()
                    .firstName(request.firstName())
                    .lastName(request.lastName())
                    .email(request.email())
                    .build();

            try {
                // Flush now, so a sign-up racing this one for the same email fails here
                repository.saveAndFlush(user);
            } catch (DataIntegrityViolationException e) {
                throw new ResourceAlreadyExistsException("Email already exists");
            }
            log.info("New user registered: {}", LogMasking.email(user.getEmail()));

            String token = verificationTokenService.generateToken(user);
            return new SignedUp(helper.mapToFarmerDTO(user), new VerificationEmailRequested(
                    request.email(),
                    request.firstName(),
                    generateConfirmationUrl(token)
            ));
        });

        eventPublisher.publishEvent(signedUp.email());
        return signedUp.user();
    }

    /**
     * Sends a new verification email when the account exists and is unverified. Answers the
     * same way in every case, so the endpoint can't be used to find out which emails exist.
     */
    public void resendVerificationEmail(ResendRequest request) {
        transaction.execute(status -> repository.findByEmailForUpdate(request.email())
                        .filter(user -> !user.isEmailVerified())
                        .flatMap(this::verificationEmailFor))
                .ifPresent(eventPublisher::publishEvent);
    }

    // Verify Email
    @Transactional
    public void confirmEmail(String token) {
        // Validate token and get farmer in one call
        Farmer user = verificationTokenService.getFarmerFromToken(token);

        // Mail scanners often open the link before the user does; the user's own click
        // should still land on a success page
        if (user.isEmailVerified()) {
            log.info("Email already verified for: {}", LogMasking.email(user.getEmail()));
            return;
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
    public void requestLoginCode(String email) {
        transaction.execute(status -> loginEmailFor(email)).ifPresent(eventPublisher::publishEvent);
    }

    // The email requestLoginCode should send, if any. The farmer row is locked, so a
    // concurrent request for the same account waits and then sees this one's cooldown.
    private Optional<Object> loginEmailFor(String email) {
        Farmer user = repository.findByEmailForUpdate(email).orElse(null);

        // Unverified accounts are also disabled until they verify, so only a verified
        // and disabled account counts as deactivated
        if (user == null || (user.isEmailVerified() && !user.isAccountEnabled())) {
            log.info("Login code requested for an unknown or disabled account");
            return Optional.empty();
        }

        if (!user.isEmailVerified()) {
            return verificationEmailFor(user).map(Object.class::cast);
        }

        Optional<String> code = otpService.generateCode(email);
        if (code.isEmpty()) {
            log.info("Login code for {} requested again within the cooldown; not sent", LogMasking.email(email));
            return Optional.empty();
        }
        log.info("Login code sent to: {}", LogMasking.email(email));
        return Optional.of(new LoginOtpRequested(email, user.getFirstName(), code.get()));
    }

    // Verify Login OTP. A wrong code must not roll back, so that the guess stays counted.
    @Transactional(noRollbackFor = ValidationException.class)
    public LoginResponse verifyOtpCode(VerifyLoginOtpRequest request, boolean includeFarms) {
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
                helper.mapToFarmerDTO(user, includeFarms)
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
    public FarmerDTO getUserProfile(UUID id, boolean includeFarms) {
        Farmer user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));

        return helper.mapToFarmerDTO(user, includeFarms);
    }

    //  Update User
    @Transactional
    public FarmerDTO updateUserProfile(UUID id, UpdateFarmerRequest request, boolean includeFarms) {
        Farmer user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));

        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        // Optional: leaving it out keeps the current image, and a blank value removes it
        if (request.imageUrl() != null) {
            user.setImageUrl(request.imageUrl().isBlank() ? null : request.imageUrl().trim());
        }

        log.info("Profile updated for user: {}", LogMasking.email(user.getEmail()));
        return helper.mapToFarmerDTO(repository.save(user), includeFarms);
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

    //  Delete Account, then its stored files once the delete has committed
    public void deleteAccount(UUID id) {
        List<String> storedFiles = transaction.execute(status -> {
            // Locked, so no farm can be added to the account while it is deleted
            Farmer user = repository.findByIdForUpdate(id)
                    .orElseThrow(() -> new NotFoundException("User not found"));

            // A few statements, children first, rather than loading every farm and file
            List<String> paths = boundaryRepository.findFilePathsByFarmerId(id);
            boundaryRepository.deleteAllByFarmerId(id);
            farmRepository.deleteAllByFarmerId(id);
            verificationTokenService.deleteTokensFor(user);
            otpService.deleteCodesFor(user.getEmail());
            repository.deleteFarmerById(id);

            log.warn("Account deleted: {}", LogMasking.email(user.getEmail()));
            return paths;
        });

        eventPublisher.publishEvent(new StoredFilesDeleted(storedFiles));
    }

    private void validateEmailFormat(String email) {
        if (email == null || !email.matches("^[A-Za-z0-9+_.-]+@(.+)$")) {
            throw new ValidationException("Invalid email format");
        }
    }

    // A new verification email for the farmer, unless one went out within the cooldown
    private Optional<VerificationEmailRequested> verificationEmailFor(Farmer user) {
        Optional<String> token = verificationTokenService.generateTokenIfCooledDown(user);
        if (token.isEmpty()) {
            log.info("Verification email for {} requested again within the cooldown; not sent",
                    LogMasking.email(user.getEmail()));
        }
        return token.map(value -> new VerificationEmailRequested(
                user.getEmail(), user.getFirstName(), generateConfirmationUrl(value)));
    }


    private String generateConfirmationUrl(String token) {
        return backendBaseUrl + "/auth/confirm-email?token=" + token;
    }
}