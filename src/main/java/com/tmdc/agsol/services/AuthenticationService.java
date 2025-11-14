package com.tmdc.agsol.services;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.models.MyUserEntity;
import com.tmdc.agsol.repositories.AuthenticationRepository;
import com.tmdc.agsol.repositories.OtpRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

//@Service
//public class AuthenticationService {
//    final AuthenticationRepository repository;
//
//    public AuthenticationService(AuthenticationRepository repository) {
//        this.repository = repository;
//    }
//
//    public ApiResponse<MyUserEntity> createAccount(CreateAccountRequest request) {
//        ApiResponse<MyUserEntity> response = new ApiResponse<>();
//
//        if (repository.findByEmail(request.email()) != null) {
//            response.setError("Email already registered");
//            response.setStatus(ApiResponseStatus.failure);
//            return response;
//        }
//
//        MyUserEntity user = MyUserEntity.builder()
//                .firstName(request.firstName())
//                .surname(request.surname())
//                .email(request.email())
//                .build();
//
//
//        MyUserEntity savedUser = repository.save(user);
//        response.setData(savedUser);
//        response.setMessage("Account created successfully");
//        response.setStatus(ApiResponseStatus.success);
//        return response;
//    }
//}
//

@Service
public class AuthenticationService {
    private final AuthenticationRepository repository;
    private final OtpRepository otpRepository;
    private final EmailService emailService;

    public AuthenticationService(AuthenticationRepository repository, OtpRepository otpRepository, EmailService emailService) {
        this.repository = repository;
        this.otpRepository = otpRepository;
        this.emailService = emailService;
    }

    private static final Logger logger = LoggerFactory.getLogger(AuthenticationService.class);

    // Sign Up
    @Transactional
    public ApiResponse signUp(SignUpRequest request) {
        // Check if user already exists
        if (userRepository.existsByEmail(request.getEmail())) {
            return ApiResponse.builder()
                    .success(false)
                    .message("User with this email already exists")
                    .build();
        }

        // Create new user
        MyUserEntity user = MyUserEntity.builder()
                .firstName(request.getFirstName())
                .surname(request.getSurname())
                .email(request.getEmail())
                .emailVerified(false)
                .active(true)
                .build();

        userRepository.save(user);

        // Generate and send OTP
        String otpCode = generateOTP();
        OtpEntity otp = OtpEntity.builder()
                .email(request.getEmail())
                .otpCode(otpCode)
                .otpType(OtpType.EMAIL_VERIFICATION)
                .verified(false)
                .build();

        otpRepository.save(otp);
        emailService.sendOtpEmail(request.getEmail(), otpCode, OtpType.EMAIL_VERIFICATION);

        return ApiResponse.builder()
                .success(true)
                .message("User registered successfully. Please check your email for verification code.")
                .data(user)
                .build();
    }

    // Verify Email
    @Transactional
    public ApiResponse verifyEmail(VerifyEmailRequest request) {
        // Find user
        MyUserEntity user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (user.isEmailVerified()) {
            return ApiResponse.builder()
                    .success(false)
                    .message("Email already verified")
                    .build();
        }

        // Verify OTP
        OtpEntity otp = otpRepository.findByEmailAndOtpCodeAndOtpTypeAndVerifiedFalse(
                        request.getEmail(), request.getOtpCode(), OtpType.EMAIL_VERIFICATION)
                .orElseThrow(() -> new RuntimeException("Invalid OTP code"));

        if (otp.isExpired()) {
            return ApiResponse.builder()
                    .success(false)
                    .message("OTP code has expired. Please request a new one.")
                    .build();
        }

        // Mark OTP as verified
        otp.setVerified(true);
        otp.setVerifiedAt(LocalDateTime.now());
        otpRepository.save(otp);

        // Mark user email as verified
        user.setEmailVerified(true);
        user.setEmailVerifiedAt(LocalDateTime.now());
        userRepository.save(user);

        return ApiResponse.builder()
                .success(true)
                .message("Email verified successfully. You can now login.")
                .data(user)
                .build();
    }

    // Resend Verification OTP
    @Transactional
    public ApiResponse resendVerificationOTP(String email) {
        MyUserEntity user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (user.isEmailVerified()) {
            return ApiResponse.builder()
                    .success(false)
                    .message("Email already verified")
                    .build();
        }

        // Delete old OTPs
        List<OtpEntity> oldOtps = otpRepository.findByEmailAndOtpTypeAndVerifiedFalse(
                email, OtpType.EMAIL_VERIFICATION);
        otpRepository.deleteAll(oldOtps);

        // Generate new OTP
        String otpCode = generateOTP();
        OtpEntity otp = OtpEntity.builder()
                .email(email)
                .otpCode(otpCode)
                .otpType(OtpType.EMAIL_VERIFICATION)
                .verified(false)
                .build();

        otpRepository.save(otp);
        emailService.sendOtpEmail(email, otpCode, OtpType.EMAIL_VERIFICATION);

        return ApiResponse.builder()
                .success(true)
                .message("Verification code sent to your email")
                .build();
    }

    // Request Login OTP
    @Transactional
    public ApiResponse requestLoginOTP(LoginRequest request) {
        MyUserEntity user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (!user.isEmailVerified()) {
            return ApiResponse.builder()
                    .success(false)
                    .message("Please verify your email first")
                    .build();
        }

        if (!user.isActive()) {
            return ApiResponse.builder()
                    .success(false)
                    .message("Account is deactivated. Please contact support.")
                    .build();
        }

        // Delete old login OTPs
        List<OtpEntity> oldOtps = otpRepository.findByEmailAndOtpTypeAndVerifiedFalse(
                request.getEmail(), OtpType.LOGIN);
        otpRepository.deleteAll(oldOtps);

        // Generate new OTP
        String otpCode = generateOTP();
        OtpEntity otp = OtpEntity.builder()
                .email(request.getEmail())
                .otpCode(otpCode)
                .otpType(OtpType.LOGIN)
                .verified(false)
                .build();

        otpRepository.save(otp);
        emailService.sendOtpEmail(request.getEmail(), otpCode, OtpType.LOGIN);

        return ApiResponse.builder()
                .success(true)
                .message("Login code sent to your email")
                .build();
    }

    // Verify Login OTP
    @Transactional
    public ApiResponse verifyLoginOTP(LoginVerifyRequest request) {
        MyUserEntity user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("User not found"));

        // Verify OTP
        OtpEntity otp = otpRepository.findByEmailAndOtpCodeAndOtpTypeAndVerifiedFalse(
                        request.getEmail(), request.getOtpCode(), OtpType.LOGIN)
                .orElseThrow(() -> new RuntimeException("Invalid OTP code"));

        if (otp.isExpired()) {
            return ApiResponse.builder()
                    .success(false)
                    .message("OTP code has expired. Please request a new one.")
                    .build();
        }

        // Mark OTP as verified
        otp.setVerified(true);
        otp.setVerifiedAt(LocalDateTime.now());
        otpRepository.save(otp);

        // Update last login time
        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        // TODO: Generate JWT token here if needed

        return ApiResponse.builder()
                .success(true)
                .message("Login successful")
                .data(user)
                .build();
    }

    // Forgot Password - Request OTP
    @Transactional
    public ApiResponse forgotPassword(ForgotPasswordRequest request) {
        MyUserEntity user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (!user.isEmailVerified()) {
            return ApiResponse.builder()
                    .success(false)
                    .message("Please verify your email first")
                    .build();
        }

        // Delete old password reset OTPs
        List<OtpEntity> oldOtps = otpRepository.findByEmailAndOtpTypeAndVerifiedFalse(
                request.getEmail(), OtpType.PASSWORD_RESET);
        otpRepository.deleteAll(oldOtps);

        // Generate new OTP
        String otpCode = generateOTP();
        OtpEntity otp = OtpEntity.builder()
                .email(request.getEmail())
                .otpCode(otpCode)
                .otpType(OtpType.PASSWORD_RESET)
                .verified(false)
                .build();

        otpRepository.save(otp);
        emailService.sendOtpEmail(request.getEmail(), otpCode, OtpType.PASSWORD_RESET);

        return ApiResponse.builder()
                .success(true)
                .message("Password reset code sent to your email")
                .build();
    }

    // Reset Password - Verify OTP
    @Transactional
    public ApiResponse resetPassword(ResetPasswordRequest request) {
        MyUserEntity user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("User not found"));

        // Verify OTP
        OtpEntity otp = otpRepository.findByEmailAndOtpCodeAndOtpTypeAndVerifiedFalse(
                        request.getEmail(), request.getOtpCode(), OtpType.PASSWORD_RESET)
                .orElseThrow(() -> new RuntimeException("Invalid OTP code"));

        if (otp.isExpired()) {
            return ApiResponse.builder()
                    .success(false)
                    .message("OTP code has expired. Please request a new one.")
                    .build();
        }

        // Mark OTP as verified
        otp.setVerified(true);
        otp.setVerifiedAt(LocalDateTime.now());
        otpRepository.save(otp);

        // Note: Since we're using OTP for login, there's no password to reset
        // This confirms the user's identity for account recovery

        return ApiResponse.builder()
                .success(true)
                .message("Identity verified. You can now login with OTP.")
                .data(user)
                .build();
    }

    // Get User Profile
    public ApiResponse getUserProfile(String email) {
        MyUserEntity user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));

        return ApiResponse.builder()
                .success(true)
                .message("User profile retrieved")
                .data(user)
                .build();
    }

    // Update User Profile
    @Transactional
    public ApiResponse updateUserProfile(String email, SignUpRequest request) {
        MyUserEntity user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));

        user.setFirstName(request.getFirstName());
        user.setSurname(request.getSurname());

        // If email is changed, require re-verification
        if (!user.getEmail().equals(request.getEmail())) {
            if (userRepository.existsByEmail(request.getEmail())) {
                return ApiResponse.builder()
                        .success(false)
                        .message("Email already in use")
                        .build();
            }
            user.setEmail(request.getEmail());
            user.setEmailVerified(false);

            // Send verification OTP to new email
            String otpCode = generateOTP();
            OtpEntity otp = OtpEntity.builder()
                    .email(request.getEmail())
                    .otpCode(otpCode)
                    .otpType(OtpType.EMAIL_VERIFICATION)
                    .verified(false)
                    .build();

            otpRepository.save(otp);
            emailService.sendOtpEmail(request.getEmail(), otpCode, OtpType.EMAIL_VERIFICATION);
        }

        userRepository.save(user);

        return ApiResponse.builder()
                .success(true)
                .message("Profile updated successfully")
                .data(user)
                .build();
    }

    // Deactivate Account
    @Transactional
    public ApiResponse deactivateAccount(String email) {
        MyUserEntity user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));

        user.setActive(false);
        userRepository.save(user);

        return ApiResponse.builder()
                .success(true)
                .message("Account deactivated successfully")
                .build();
    }

    // Helper method to generate 6-digit OTP
    private String generateOTP() {
        Random random = new Random();
        int otp = 100000 + random.nextInt(900000);
        return String.valueOf(otp);
    }
}