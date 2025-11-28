package com.tmdc.agsol.services;

import com.tmdc.agsol.dtos.*;
import com.tmdc.agsol.enums.OtpType;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.ResourceAlreadyExistsException;
import com.tmdc.agsol.exception.UnauthorizedException;
import com.tmdc.agsol.exception.ValidationException;
import com.tmdc.agsol.models.FarmEntity;
import com.tmdc.agsol.models.FarmerEntity;
import com.tmdc.agsol.models.GeoFileEntity;
import com.tmdc.agsol.models.OtpEntity;
import com.tmdc.agsol.repositories.AuthenticationRepository;
import com.tmdc.agsol.repositories.OtpRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthenticationService {
    private static final Logger logger = LoggerFactory.getLogger(AuthenticationService.class);
    private final AuthenticationRepository repository;
    private final OtpRepository otpRepository;
    private final EmailService emailService;

    // Sign Up
    @Transactional
    public FarmerDTO signUp(SignUpRequest request) {
        if (repository.existsByEmail(request.email())) {
            throw new ResourceAlreadyExistsException("Email already exists");
        }

        FarmerEntity user = FarmerEntity.builder()
                .firstName(request.firstName())
                .surname(request.surname())
                .email(request.email())
                .build();
        repository.save(user);

        String otpCode = generateOTP();
        OtpEntity otp = OtpEntity.builder()
                .email(request.email())
                .otpCode(otpCode)
                .otpType(OtpType.EMAIL_VERIFICATION)
                .build();
        otpRepository.save(otp);

        emailService.sendEmailConfirmation(
                request.email(),
                request.firstName(),
                "",
                OtpType.EMAIL_VERIFICATION)
        ;

        return mapToDto(user);
    }


    // Verify Email
    @Transactional
    public FarmerDTO verifyEmail(VerifyOtpRequest request) {
        FarmerEntity user = repository.findByEmail(request.email())
                .orElseThrow(() -> new NotFoundException("Email not found"));

        if (user.isEmailVerified()) {
            throw new ValidationException("Email already verified");
        }

        OtpEntity otp = otpRepository.findByEmailAndOtpCodeAndOtpType(
                        request.email(), request.code(), OtpType.EMAIL_VERIFICATION)
                .orElseThrow(() -> new NotFoundException("Invalid OTP code"));

        if (otp.isExpired()) {
            throw new ValidationException("OTP code has expired. Please request a new one.");
        }

        // Mark OTP as verified
        otp.setVerified(true);
        otp.setVerifiedAt(LocalDateTime.now());
        otpRepository.save(otp);

        // Mark user email as verified
        user.setEmailVerified(true);
        user.setAccountEnabled(true);
        user.setEmailVerifiedAt(Instant.now());

        return mapToDto(repository.save(user));
    }

    // Resend Verification OTP
    @Transactional
    public void resendVerificationOTP(ResendCodeRequest request) {
        FarmerEntity user = repository.findByEmail(request.email())
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (user.isEmailVerified()) {
            throw new ValidationException("Email already verified");
        }

        List<OtpEntity> expiredCodes = otpRepository.findByEmailAndOtpType(
                request.email(), OtpType.EMAIL_VERIFICATION);
        otpRepository.deleteAll(expiredCodes);

        String otpCode = generateOTP();
        OtpEntity otp = OtpEntity.builder()
                .email(request.email())
                .otpCode(otpCode)
                .otpType(OtpType.EMAIL_VERIFICATION)
                .verified(false)
                .build();

        otpRepository.save(otp);
        emailService.sendOtpEmail(request.email(), user.getFirstName(), otpCode, OtpType.EMAIL_VERIFICATION);
    }

    // Request Login OTP
    @Transactional
    public void sendLoginOtp(LoginRequest request) {
        FarmerEntity user = repository.findByEmail(request.email())
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (!user.isEmailVerified()) {
            throw new UnauthorizedException("Please verify your email first");
        }

        if (!user.isAccountEnabled()) {
            throw new UnauthorizedException("Account is deactivated. Please contact support.");
        }

        // Delete old login OTPs
        List<OtpEntity> expiredOtp = otpRepository.findByEmailAndOtpType(
                request.email(), OtpType.LOGIN);
        otpRepository.deleteAll(expiredOtp);

        // Generate new OTP
        String otpCode = generateOTP();
        OtpEntity otp = OtpEntity.builder()
                .email(request.email())
                .otpCode(otpCode)
                .otpType(OtpType.LOGIN)
                .verified(false)
                .build();

        otpRepository.save(otp);
        emailService.sendOtpEmail(request.email(), user.getFirstName(), otpCode, OtpType.LOGIN);
    }

    // Verify Login OTP
    @Transactional
    public FarmerDTO verifyLoginOtpCode(VerifyOtpRequest request) {
        FarmerEntity user = repository.findByEmail(request.email())
                .orElseThrow(() -> new NotFoundException("User not found"));

        OtpEntity otp = otpRepository.findByEmailAndOtpCodeAndOtpType(
                        request.email(), request.code(), OtpType.EMAIL_VERIFICATION)
                .orElseThrow(() -> new NotFoundException("Invalid OTP code"));

        if (otp.isExpired()) {
            throw new ValidationException("OTP code has expired. Please request a new one.");
        }

        // Mark OTP as verified
        otp.setVerified(true);
        otp.setVerifiedAt(LocalDateTime.now());
        otpRepository.save(otp);

        // Update last login time
        user.setLastLoginAt(Instant.now());
        // TODO: Generate JWT token here if needed

        return mapToDto(repository.save(user));
    }


    // Get User Profile
    public FarmerDTO getUserProfile(UUID id) {
        FarmerEntity user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));

        return mapToDto(user);
    }

    // Update User Profile
//    @Transactional
//    public ApiResponse<MyUserEntity> updateUserProfile(String email, SignUpRequest request) {
//        Optional<MyUserEntity> userOptional = repository.findByEmail(email);
//        if (userOptional.isEmpty()) {
//            return ApiResponse.error("User not found");
//        }
//
//        MyUserEntity user = userOptional.get();
//
//        user.setFirstName(request.firstName());
//        user.setSurname(request.surname());
//
//        // If email is changed, require re-verification
//        if (!user.getEmail().equals(request.email())) {
//            if (repository.existsByEmail(request.email())) {
//                return ApiResponse.fail("Email already in use");
//            }
//            user.setEmail(request.email());
//            user.setEmailVerified(false);
//
//            // Send verification OTP to new email
//            String otpCode = generateOTP();
//            OtpEntity otp = OtpEntity.builder()
//                    .email(request.email())
//                    .otpCode(otpCode)
//                    .otpType(OtpType.EMAIL_VERIFICATION)
//                    .verified(false)
//                    .build();
//
//            otpRepository.save(otp);
//            emailService.sendOtpEmail(request.email(), otpCode, OtpType.EMAIL_VERIFICATION);
//        }
//
//        repository.save(user);
//
//        return ApiResponse.success("Profile updated successfully", user);
//    }

    //  Deactivate Account
    @Transactional
    public void deactivateAccount(UUID id) {
        FarmerEntity user = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));
        user.setAccountEnabled(false);

        repository.save(user);
    }

    // Helper method to generate 4-digit OTP
    private String generateOTP() {
        Random random = new Random();
        int otp = 1000 + random.nextInt(9000);
        return String.valueOf(otp);
    }

    private FarmerDTO mapToDto(FarmerEntity farmer) {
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

    private FarmDTO mapToFarmDto(FarmEntity farm) {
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

    private GeoFileDTO mapToGeoFileDto(GeoFileEntity file) {
        return new GeoFileDTO(
                file.getId(),
                file.getFilename(),
                file.getFileType(),
                file.getFileContent(),
                file.getUploadedAt()
        );
    }
}