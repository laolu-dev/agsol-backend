package com.tmdc.agsol.services;

import com.tmdc.agsol.exception.ValidationException;
import com.tmdc.agsol.models.OtpCode;
import com.tmdc.agsol.repositories.OtpRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class OtpService {
    static final String INVALID_CODE = "Invalid or expired code. Please request a new one.";
    static final String TOO_MANY_ATTEMPTS = "Too many incorrect attempts. Please request a new code.";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final OtpRepository otpRepository;

    @Value("${app.otp.length:6}")
    private int codeLength;

    @Value("${app.otp.max-attempts:5}")
    private int maxAttempts;

    @Value("${app.otp.resend-cooldown:60s}")
    private Duration resendCooldown;

    /**
     * Issues a new code, replacing any earlier one. Returns empty when the last code was
     * issued less than the cooldown ago, so one address can't be flooded with emails.
     */
    @Transactional
    public Optional<String> generateCode(String email) {
        Optional<OtpCode> latest = otpRepository.findFirstByEmailOrderByCreatedAtDesc(email);
        if (latest.isPresent() && latest.get().getCreatedAt().plus(resendCooldown).isAfter(Instant.now())) {
            return Optional.empty();
        }

        otpRepository.deleteByEmail(email);

        OtpCode otp = OtpCode.builder()
                .email(email)
                .otpCode(randomDigits())
                .build();

        return Optional.of(otpRepository.save(otp).getOtpCode());
    }

    /**
     * Checks a code and consumes it on success. The code's row stays locked until the
     * transaction ends, so concurrent guesses are counted one by one and a code can only
     * be used once. A wrong guess throws without rolling back, so it is still counted;
     * callers must not roll back on ValidationException either.
     */
    @Transactional(noRollbackFor = ValidationException.class)
    public void verifyCode(String email, String otpCode) {
        OtpCode otp = otpRepository.findLatestByEmailForUpdate(email)
                .filter(code -> !code.isExpired())
                .orElseThrow(() -> new ValidationException(INVALID_CODE));

        if (!matches(otp.getOtpCode(), otpCode)) {
            otp.setAttempts(otp.getAttempts() + 1);

            if (otp.getAttempts() >= maxAttempts) {
                otpRepository.delete(otp);
                throw new ValidationException(TOO_MANY_ATTEMPTS);
            }

            otpRepository.save(otp);
            throw new ValidationException(INVALID_CODE);
        }

        // Single use
        otpRepository.delete(otp);
    }

    @Transactional
    public void deleteCodesFor(String email) {
        otpRepository.deleteByEmail(email);
    }

    @Transactional
    public void deleteExpiredCodes() {
        otpRepository.deleteByExpiresAtBefore(Instant.now());
    }

    private String randomDigits() {
        StringBuilder code = new StringBuilder(codeLength);
        for (int i = 0; i < codeLength; i++) {
            code.append(RANDOM.nextInt(10));
        }
        return code.toString();
    }

    private static boolean matches(String expected, String given) {
        return given != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                given.trim().getBytes(StandardCharsets.UTF_8)
        );
    }
}
