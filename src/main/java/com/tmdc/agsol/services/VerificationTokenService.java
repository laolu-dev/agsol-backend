package com.tmdc.agsol.services;

import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.TokenAlreadyUsedException;
import com.tmdc.agsol.exception.TokenExpiredException;
import com.tmdc.agsol.models.Farmer;
import com.tmdc.agsol.models.VerificationToken;
import com.tmdc.agsol.repositories.VerificationTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class VerificationTokenService {
    private final VerificationTokenRepository tokenRepository;

    @Value("${app.verification.token.expiry-hours}")
    private int expiryHours;

    @Value("${app.verification.resend-cooldown:60s}")
    private Duration resendCooldown;

    /**
     * Like {@link #generateToken}, but returns empty when the farmer's last token was issued
     * less than the cooldown ago, so one address can't be flooded with emails.
     */
    @Transactional
    public Optional<String> generateTokenIfCooledDown(Farmer farmer) {
        boolean tooSoon = tokenRepository.findFirstByFarmerOrderByCreatedAtDesc(farmer)
                .map(latest -> latest.getCreatedAt().plus(resendCooldown).isAfter(Instant.now()))
                .orElse(false);

        return tooSoon ? Optional.empty() : Optional.of(generateToken(farmer));
    }

    /**
     * Generate verification token for user
     */
    @Transactional
    public String generateToken(Farmer farmer) {
        // Delete any existing unused tokens for this user
        tokenRepository.deleteUnusedTokensByFarmer(farmer);

        // Generate new token
        String token = UUID.randomUUID().toString();

        VerificationToken verificationToken = VerificationToken.builder()
                .token(token)
                .farmer(farmer)
                .expiredAt(Instant.now().plus(expiryHours, ChronoUnit.HOURS))
                .build();

        tokenRepository.save(verificationToken);

        log.debug("Generated verification token for farmer: {}", farmer.getId());

        return token;
    }

    /**
     * Validate and confirm token
     */
    @Transactional
    public void confirmToken(String token) {
        VerificationToken verificationToken = tokenRepository.findByToken(token)
                .orElseThrow(() -> new NotFoundException("Token not found"));

        if (verificationToken.isUsed()) {
            throw new TokenAlreadyUsedException("Token has already been used");
        }

        if (verificationToken.isExpired()) {
            throw new TokenExpiredException("Token has expired");
        }

        // Mark as confirmed
        verificationToken.setUsedAt(Instant.now());
        verificationToken.setUsed(true);
        tokenRepository.save(verificationToken);

        log.info("Token confirmed for farmer: {}", verificationToken.getFarmer().getId());
    }

    /**
     * Get user from token
     */
    public Farmer getFarmerFromToken(String token) {
        return tokenRepository.findByToken(token)
                .map(VerificationToken::getFarmer)
                .orElseThrow(() -> new NotFoundException("Token not found or invalid"));
    }

    @Transactional
    public void deleteTokensFor(Farmer farmer) {
        tokenRepository.deleteAllByFarmer(farmer);
    }

    /**
     * Clean up expired tokens. Triggered daily by Vercel Cron via CronController.
     */
    @Transactional
    public void deleteExpiredTokens() {
        tokenRepository.deleteByExpiredAtBefore(Instant.now());
        log.info("Deleted expired tokens at: {}", Instant.now());
    }
}