package com.tmdc.agsol.services;

import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.models.Farmer;
import com.tmdc.agsol.models.VerificationToken;
import com.tmdc.agsol.repositories.VerificationTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class VerificationTokenService {
    private final VerificationTokenRepository tokenRepository;

    @Value("${app.verification.token.expiry-hours}")
    private int expiryHours;

    /**
     * Generate verification token for user
     */
    @Transactional
    public String generateToken(Farmer farmer) {
        // Delete any existing unused tokens for this user
        tokenRepository.findByFarmerAndUsedFalse(farmer)
                .ifPresent(tokenRepository::delete);

        // Generate new token
        String token = UUID.randomUUID().toString();

        VerificationToken verificationToken = VerificationToken.builder()
                .token(token)
                .farmer(farmer)
                .expiryDate(LocalDateTime.now().plusHours(expiryHours))
                .build();

        tokenRepository.save(verificationToken);

        return token;
    }

    /**
     * Validate and confirm token
     */
    @Transactional
    public boolean confirmToken(String token) {
        VerificationToken verificationToken = tokenRepository.findByToken(token)
                .orElseThrow(() -> new NotFoundException("Token not found"));

        if (verificationToken.isUsed()) {
            return false; // Already used
        }

        if (verificationToken.isExpired()) {
            return false; // Expired
        }

        // Mark as confirmed
        verificationToken.setConfirmedAt(LocalDateTime.now());
        verificationToken.setUsed(true);
        tokenRepository.save(verificationToken);

        return true;
    }

    /**
     * Get user from token
     */
    public Farmer getUserFromToken(String token) {
        return tokenRepository.findByToken(token)
                .map(VerificationToken::getFarmer)
                .orElseThrow(() -> new NotFoundException("This user does not exist"));
    }

    /**
     * Clean up expired tokens (call this periodically)
     */
    @Transactional
    public void deleteExpiredTokens() {
        tokenRepository.deleteByExpiryDateBefore(LocalDateTime.now());
    }
}