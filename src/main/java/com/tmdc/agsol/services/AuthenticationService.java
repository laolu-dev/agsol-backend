package com.tmdc.agsol.services;

import com.tmdc.agsol.dtos.*;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.ResourceAlreadyExistsException;
import com.tmdc.agsol.exception.UnauthorizedException;
import com.tmdc.agsol.exception.ValidationException;
import com.tmdc.agsol.models.Farm;
import com.tmdc.agsol.models.Farmer;
import com.tmdc.agsol.models.GeoFile;
import com.tmdc.agsol.repositories.AuthenticationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthenticationService {
    private final OtpService otpService;
    private final EmailService emailService;
    private final VerificationTokenService verificationTokenService;
    private final AuthenticationRepository repository;

    @Value("${app.base-url}")
    private String baseUrl;

    // Sign Up
    @Transactional
    public FarmerDTO signUp(SignUpRequest request) {
        if (repository.existsByEmail(request.email())) {
            throw new ResourceAlreadyExistsException("Email already exists");
        }

        Farmer user = Farmer.builder()
                .firstName(request.firstName())
                .surname(request.surname())
                .email(request.email())
                .build();

        repository.save(user);

        String token = verificationTokenService.generateToken(user);
        String confirmationUrl = generateConfirmationUrl(token);

        emailService.sendVerificationEmail(
                request.email(),
                request.firstName(),
                confirmationUrl
        );

        return mapToDto(user);
    }

    //    // Verify Email
    @Transactional
    public FarmerDTO confirmEmail(String token) {
        // Validate token
        if (!verificationTokenService.confirmToken(token))
            throw new ValidationException("Invalid or expired verification token");

        // Get user from token
        Farmer user = verificationTokenService.getUserFromToken(token);

        if (user.isEmailVerified())
            throw new ValidationException("Email already verified");

        // Mark user email as verified
        user.setEmailVerified(true);
        user.setAccountEnabled(true);
        user.setEmailVerifiedAt(Instant.now());

        return mapToDto(repository.save(user));
    }

    // Request Login OTP
    @Transactional
    public void sendOtpCode(LoginRequest request) {
        Farmer user = repository.findByEmail(request.email())
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (!user.isEmailVerified())
            throw new UnauthorizedException("Please verify your email first");

        if (!user.isAccountEnabled())
            throw new UnauthorizedException("Account is deactivated. Please contact support.");

        String otpCode = otpService.generateCode(request.email())
                .getOtpCode();

        emailService.sendOtp(request.email(), user.getFirstName(), otpCode);
    }

    // Resend Verification OTP
    @Transactional
    public void resendLoginOtp(ResendCodeRequest request) {
        Farmer user = repository.findByEmail(request.email())
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (!user.isEmailVerified())
            throw new UnauthorizedException("Please verify your email first");

        if (!user.isAccountEnabled())
            throw new UnauthorizedException("Account is deactivated. Please contact support.");

        String otpCode = otpService.generateCode(request.email())
                .getOtpCode();

        emailService.sendVerificationEmail(request.email(), user.getFirstName(), otpCode);
    }


    // Verify Login OTP
    @Transactional
    public FarmerDTO verifyOtpCode(VerifyOtpRequest request) {
        Farmer user = repository.findByEmail(request.email())
                .orElseThrow(() -> new NotFoundException("User not found"));

        otpService.verifyCode(request.email(), request.code());

        // Update last login time
        user.setLastLoginAt(Instant.now());
        // TODO: Generate JWT token here if needed

        return mapToDto(repository.save(user));
    }


    // Get User Profile
    public FarmerDTO getUserProfile(UUID id) {
        Farmer user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));

        return mapToDto(user);
    }

    //  Deactivate Account
    @Transactional
    public void deactivateAccount(UUID id) {
        Farmer user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));
        user.setAccountEnabled(false);

        repository.save(user);
    }

    private String generateConfirmationUrl(String token) {
        return baseUrl + "/#/confirm-email?token=" + token;
    }

    private FarmerDTO mapToDto(Farmer farmer) {
        return new FarmerDTO(
                farmer.getId(),
                farmer.getFirstName(),
                farmer.getSurname(),
                farmer.getEmail(),
                farmer.isEmailVerified(),
                farmer.isAccountEnabled(),
                farmer.getCreatedAt(),
                farmer.getFarms()
                        .stream()
                        .map(this::mapToFarmDto).toList()
        );
    }

    private FarmDTO mapToFarmDto(Farm farm) {
        return new FarmDTO(
                farm.getId(),
                farm.getName(),
                farm.getLocation(),
                farm.getFiles()
                        .stream()
                        .map(this::mapToGeoFileDto)
                        .toList()
        );
    }

    private GeoFileDTO mapToGeoFileDto(GeoFile file) {
        return new GeoFileDTO(
                file.getId(),
                file.getFarm().getId(),
                file.getName(),
                file.getFileType(),
                file.getOriginalFileName(),
                file.getCreatedAt()
        );
    }
}