package com.tmdc.agsol.services;

import com.tmdc.agsol.config.JwtProperties;
import com.tmdc.agsol.exception.ValidationException;
import com.tmdc.agsol.models.OtpCode;
import com.tmdc.agsol.repositories.OtpRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Login codes are stored as an HMAC-SHA256 of the email and code, keyed with a key derived
 * from the JWT secret. A 6-digit code has only a million values, so a plain or salted hash
 * could be reversed from a database dump in seconds; without the key it can't.
 */
@Service
@RequiredArgsConstructor
public class OtpService {
    static final String INVALID_CODE = "Invalid or expired code. Please request a new one.";
    static final String TOO_MANY_ATTEMPTS = "Too many incorrect attempts. Please request a new code.";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String HMAC = "HmacSHA256";

    private final OtpRepository otpRepository;
    private final JwtProperties jwtProperties;

    @Value("${app.otp.length:6}")
    private int codeLength;

    @Value("${app.otp.max-attempts:5}")
    private int maxAttempts;

    @Value("${app.otp.resend-cooldown:60s}")
    private Duration resendCooldown;

    private SecretKeySpec hashKey;

    @PostConstruct
    void init() {
        // Codes are checked against requests limited to 6 characters
        if (codeLength < 4 || codeLength > 6) {
            throw new IllegalStateException("app.otp.length (OTP_LENGTH) must be between 4 and 6, was " + codeLength);
        }
        // A separate key for codes, so a code hash can never double as a token signature
        byte[] jwtKey = Base64.getDecoder().decode(jwtProperties.getSecretKey());
        hashKey = new SecretKeySpec(hmac(new SecretKeySpec(jwtKey, HMAC), "agsol-login-code-v1"), HMAC);
    }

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

        String code = randomDigits();
        otpRepository.save(OtpCode.builder()
                .email(email)
                .codeHash(hash(email, code))
                .build());

        return Optional.of(code);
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

        if (!matches(otp, otpCode)) {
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

    private boolean matches(OtpCode otp, String given) {
        if (given == null) {
            return false;
        }
        // Rows issued before codes were hashed keep the plaintext until they expire
        String expected = otp.getCodeHash() != null ? otp.getCodeHash() : otp.getOtpCode();
        String actual = otp.getCodeHash() != null ? hash(otp.getEmail(), given.trim()) : given.trim();
        return expected != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8)
        );
    }

    String hash(String email, String code) {
        return HexFormat.of().formatHex(hmac(hashKey, email + ":" + code));
    }

    private static byte[] hmac(SecretKeySpec key, String value) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(key);
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is unavailable", e);
        }
    }
}
