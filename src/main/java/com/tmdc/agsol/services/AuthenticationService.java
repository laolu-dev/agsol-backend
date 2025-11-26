package com.tmdc.agsol.services;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.LoginRequest;
import com.tmdc.agsol.dtos.SignUpRequest;
import com.tmdc.agsol.dtos.VerifyEmailRequest;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.enums.OtpType;
import com.tmdc.agsol.models.MyUserEntity;
import com.tmdc.agsol.models.OtpEntity;
import com.tmdc.agsol.repositories.AuthenticationRepository;
import com.tmdc.agsol.repositories.OtpRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Random;

@Service
public class AuthenticationService {
    private static final Logger logger = LoggerFactory.getLogger(AuthenticationService.class);
    private final AuthenticationRepository repository;
    private final OtpRepository otpRepository;
    private final EmailService emailService;

    public AuthenticationService(AuthenticationRepository repository, OtpRepository otpRepository, EmailService emailService) {
        this.repository = repository;
        this.otpRepository = otpRepository;
        this.emailService = emailService;
    }

    // Sign Up
//    @Transactional
//    public Optional<MyUserEntity> signUp(SignUpRequest request) throws Exception {
//        // Check if user already exists
//        if (!repository.existsByEmail(request.email())) {
//            throw
//            return ApiResponse.builder()
//                    .status(ApiStatus.ERROR)
//                    .message("User with this email already exists")
//                    .build();
//        }
//
//        // Create new user
//        MyUserEntity user = MyUserEntity.builder()
//                .firstName(request.firstName())
//                .surname(request.surname())
//                .email(request.email())
//                .emailVerified(false)
//                .active(true)
//                .build();
//
//        repository.save(user);
//
//        // Generate and send OTP
//        String otpCode = generateOTP();
//        OtpEntity otp = OtpEntity.builder()
//                .email(request.email())
//                .otpCode(otpCode)
//                .otpType(OtpType.EMAIL_VERIFICATION)
//                .verified(false)
//                .build();
//
//        otpRepository.save(otp);
//        emailService.sendOtpEmail(request.email(), otpCode, OtpType.EMAIL_VERIFICATION);
//
//        return ApiResponse.success(
//                "User registered successfully. Please check your email for verification code.",
//                user
//        );
//    }


    // Verify Email
    @Transactional
    public void verifyEmail(VerifyEmailRequest request) {
        // Find user
        Optional<MyUserEntity> userOptional = repository.findByEmail(request.email());
        if (userOptional.isEmpty()) {
            throw
            return ApiResponse.error("User not found");
        }

        MyUserEntity user = userOptional.get();

        if (user.isEmailVerified()) {
            return ApiResponse.fail("Email already verified");
        }

        // Verify OTP
        Optional<OtpEntity> otpOptional = otpRepository.findByEmailAndOtpCodeAndOtpTypeAndVerifiedFalse(
                request.email(), request.otpCode(), OtpType.EMAIL_VERIFICATION);

        if (otpOptional.isEmpty()) {
            return ApiResponse.error("Invalid OTP code");
        }

        OtpEntity otp = otpOptional.get();

        if (otp.isExpired()) {
            return ApiResponse.fail("OTP code has expired. Please request a new one.");
        }

        // Mark OTP as verified
        otp.setVerified(true);
        otp.setVerifiedAt(LocalDateTime.now());
        otpRepository.save(otp);

        // Mark user email as verified
        user.setEmailVerified(true);
        user.setEmailVerifiedAt(LocalDateTime.now());
        repository.save(user);

        return ApiResponse.success("Email verified successfully. You can now login.", user);
    }

//    // Resend Verification OTP
//    @Transactional
//    public ApiResponse<Void> resendVerificationOTP(String email) {
//        Optional<MyUserEntity> userOptional = repository.findByEmail(email);
//        if (userOptional.isEmpty()) {
//            return ApiResponse.error("User not found");
//        }
//
//        MyUserEntity user = userOptional.get();
//
//        if (user.isEmailVerified()) {
//            return ApiResponse.fail("Email already verified");
//        }
//
//        // Delete old OTPs
//        List<OtpEntity> oldOtps = otpRepository.findByEmailAndOtpTypeAndVerifiedFalse(
//                email, OtpType.EMAIL_VERIFICATION);
//        otpRepository.deleteAll(oldOtps);
//
//        // Generate new OTP
//        String otpCode = generateOTP();
//        OtpEntity otp = OtpEntity.builder()
//                .email(email)
//                .otpCode(otpCode)
//                .otpType(OtpType.EMAIL_VERIFICATION)
//                .verified(false)
//                .build();
//
//        otpRepository.save(otp);
//        emailService.sendOtpEmail(email, otpCode, OtpType.EMAIL_VERIFICATION);
//
//        return ApiResponse.success("Verification code sent to your email");
//    }

//    // Request Login OTP
//    @Transactional
//    public ApiResponse<Void> requestLoginOTP(LoginRequest request) {
//        Optional<MyUserEntity> userOptional = repository.findByEmail(request.email());
//        if (userOptional.isEmpty()) {
//            return ApiResponse.error("User not found");
//        }
//
//        MyUserEntity user = userOptional.get();
//
//        if (!user.isEmailVerified()) {
//            return ApiResponse.fail("Please verify your email first");
//        }
//
//        if (!user.isActive()) {
//            return ApiResponse.fail("Account is deactivated. Please contact support.");
//        }
//
//        // Delete old login OTPs
//        List<OtpEntity> oldOtps = otpRepository.findByEmailAndOtpTypeAndVerifiedFalse(
//                request.email(), OtpType.LOGIN);
//        otpRepository.deleteAll(oldOtps);
//
//        // Generate new OTP
//        String otpCode = generateOTP();
//        OtpEntity otp = OtpEntity.builder()
//                .email(request.email())
//                .otpCode(otpCode)
//                .otpType(OtpType.LOGIN)
//                .verified(false)
//                .build();
//
//        otpRepository.save(otp);
//        emailService.sendOtpEmail(request.email(), otpCode, OtpType.LOGIN);
//
//        return ApiResponse.success("Login code sent to your email");
//    }

    // Verify Login OTP
//    @Transactional
//    public ApiResponse<MyUserEntity> verifyLoginOTP(LoginVerifyRequest request) {
//        Optional<MyUserEntity> userOptional = repository.findByEmail(request.email());
//        if (userOptional.isEmpty()) {
//            return ApiResponse.error("User not found");
//        }
//
//        MyUserEntity user = userOptional.get();
//
//        // Verify OTP
//        Optional<OtpEntity> otpOptional = otpRepository.findByEmailAndOtpCodeAndOtpTypeAndVerifiedFalse(
//                request.email(), request.otpCode(), OtpType.LOGIN);
//
//        if (otpOptional.isEmpty()) {
//            return ApiResponse.error("Invalid OTP code");
//        }
//
//        OtpEntity otp = otpOptional.get();
//
//        if (otp.isExpired()) {
//            return ApiResponse.fail("OTP code has expired. Please request a new one.");
//        }
//
//        // Mark OTP as verified
//        otp.setVerified(true);
//        otp.setVerifiedAt(LocalDateTime.now());
//        otpRepository.save(otp);
//
//        // Update last login time
//        user.setLastLoginAt(LocalDateTime.now());
//        repository.save(user);
//
//        // TODO: Generate JWT token here if needed
//
//        return ApiResponse.success("Login successful", user);
//    }

//    // Forgot Password - Request OTP
//    @Transactional
//    public ApiResponse<Void> forgotPassword(ForgotPasswordRequest request) {
//        Optional<MyUserEntity> userOptional = repository.findByEmail(request.email());
//        if (userOptional.isEmpty()) {
//            return ApiResponse.error("User not found");
//        }
//
//        MyUserEntity user = userOptional.get();
//
//        if (!user.isEmailVerified()) {
//            return ApiResponse.fail("Please verify your email first");
//        }
//
//        // Delete old password reset OTPs
//        List<OtpEntity> oldOtps = otpRepository.findByEmailAndOtpTypeAndVerifiedFalse(
//                request.email(), OtpType.PASSWORD_RESET);
//        otpRepository.deleteAll(oldOtps);
//
//        // Generate new OTP
//        String otpCode = generateOTP();
//        OtpEntity otp = OtpEntity.builder()
//                .email(request.email())
//                .otpCode(otpCode)
//                .otpType(OtpType.PASSWORD_RESET)
//                .verified(false)
//                .build();
//
//        otpRepository.save(otp);
//        emailService.sendOtpEmail(request.email(), otpCode, OtpType.PASSWORD_RESET);
//
//        return ApiResponse.success("Password reset code sent to your email");
//    }

    // Reset Password - Verify OTP
//    @Transactional
//    public ApiResponse<MyUserEntity> resetPassword(ResetPasswordRequest request) {
//        Optional<MyUserEntity> userOptional = repository.findByEmail(request.email());
//        if (userOptional.isEmpty()) {
//            return ApiResponse.error("User not found");
//        }
//
//        MyUserEntity user = userOptional.get();
//
//        // Verify OTP
//        Optional<OtpEntity> otpOptional = otpRepository.findByEmailAndOtpCodeAndOtpTypeAndVerifiedFalse(
//                request.email(), request.otpCode(), OtpType.PASSWORD_RESET);
//
//        if (otpOptional.isEmpty()) {
//            return ApiResponse.error("Invalid OTP code");
//        }
//
//        OtpEntity otp = otpOptional.get();
//
//        if (otp.isExpired()) {
//            return ApiResponse.fail("OTP code has expired. Please request a new one.");
//        }
//
//        // Mark OTP as verified
//        otp.setVerified(true);
//        otp.setVerifiedAt(LocalDateTime.now());
//        otpRepository.save(otp);
//
//        // Note: Since we're using OTP for login, there's no password to reset
//        // This confirms the user's identity for account recovery
//
//        return ApiResponse.success("Identity verified. You can now login with OTP.", user);
//    }

//    // Get User Profile
//    public ApiResponse<MyUserEntity> getUserProfile(String email) {
//        Optional<MyUserEntity> userOptional = repository.findByEmail(email);
//        if (userOptional.isEmpty()) {
//            return ApiResponse.error("User not found");
//        }
//
//        MyUserEntity user = userOptional.get();
//
//        return ApiResponse.success("User profile retrieved", user);
//    }

//    // Update User Profile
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

//    // Deactivate Account
//    @Transactional
//    public ApiResponse<Void> deactivateAccount(String email) {
//        Optional<MyUserEntity> userOptional = repository.findByEmail(email);
//        if (userOptional.isEmpty()) {
//            return ApiResponse.error("User not found");
//        }
//
//        MyUserEntity user = userOptional.get();
//
//        user.setActive(false);
//        repository.save(user);
//
//        return ApiResponse.success("Account deactivated successfully");
//    }
//
//    // Helper method to generate 6-digit OTP
//    private String generateOTP() {
//        Random random = new Random();
//        int otp = 100000 + random.nextInt(900000);
//        return String.valueOf(otp);
//    }

}