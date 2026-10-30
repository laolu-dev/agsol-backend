package com.tmdc.agsol.services;

import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.ValidationException;
import com.tmdc.agsol.models.OtpCode;
import com.tmdc.agsol.repositories.OtpRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;

@Service
@RequiredArgsConstructor
public class OtpService {
    private final OtpRepository otpRepository;

    @Transactional
    public OtpCode generateCode(String email) {
        // Delete old login OTPs
        List<OtpCode> expiredOtp = otpRepository.findByEmail(email);
        otpRepository.deleteAll(expiredOtp);

        // Generate new OTP
        String otpCode = generateOTP();

        OtpCode otp = OtpCode.builder()
                .email(email)
                .otpCode(otpCode)
                .verified(false)
                .build();

        return otpRepository.save(otp);
    }

    @Transactional
    public void verifyCode(String email, String otpCode) {
        OtpCode otp = otpRepository.findByEmailAndOtpCode(email, otpCode)
                .orElseThrow(() -> new NotFoundException("Invalid OTP code"));

        if (otp.isExpired()) {
            throw new ValidationException("OTP code has expired. Please request a new one.");
        }

        // Mark OTP as verified
        otp.setVerified(true);
        otp.setVerifiedAt(Instant.now());
        otpRepository.save(otp);
    }

    @Transactional
    public void deleteExpiredCodes() {
        otpRepository.deleteByExpiresAtBefore(Instant.now());
    }

    // Helper method to generate 4-digit OTP
    private String generateOTP() {
        Random random = new Random();
        int otp = 1000 + random.nextInt(9000);
        return String.valueOf(otp);
    }
}
