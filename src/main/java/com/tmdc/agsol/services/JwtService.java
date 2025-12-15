package com.tmdc.agsol.services;

import com.tmdc.agsol.config.JwtProperties;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;

@Slf4j
@Service
public class JwtService {
    private final Key signingKey;
    private final JwtParser jwtParser;
    private final Duration jwtExpiration;

    public JwtService(JwtProperties properties) {
        byte[] keyBytes = Base64.getDecoder()
                .decode(properties.getSecretKey());

        if (keyBytes.length < 32) {
            throw new IllegalArgumentException(
                    "JWT secret key must be at least 256 bits (32 bytes) after Base64 decoding."
            );
        }

        this.signingKey = Keys.hmacShaKeyFor(keyBytes);

        this.jwtParser = Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .setAllowedClockSkewSeconds(60)
                .build();

        this.jwtExpiration = properties.getExpirationTime();
    }

    @PostConstruct
    public void init() {
        log.info("JwtService initialized with expiration: {}", jwtExpiration);
    }

    public String generateToken(UUID id, String email, boolean isVerified, boolean isEnabled) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", id.toString()); // Convert to String
        claims.put("emailVerified", isVerified);
        claims.put("accountEnabled", isEnabled);
        return buildToken(claims, email);
    }

    public String buildToken(Map<String, Object> extraClaims, String email) {
        Instant now = Instant.now();
        Instant expiry = now.plus(jwtExpiration);

        return Jwts.builder()
                .setClaims(extraClaims)
                .setSubject(email)
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(expiry))
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
    }

    public boolean isTokenValid(String token, String email) {
        try {
            String subject = extractEmail(token);
            return subject.equals(email) && !isTokenExpired(token);
        } catch (JwtException | IllegalArgumentException e) {
            return false; // token invalid
        }
    }

    private boolean isTokenExpired(String token) {
        Instant expiration = extractExpiration(token).toInstant();
        return expiration.isBefore(Instant.now());
    }

    public String extractEmail(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public UUID extractUserId(String token) {
        String userIdStr = extractClaim(token, claims -> claims.get("userId", String.class));
        return UUID.fromString(userIdStr);
    }

    public boolean extractIsEmailVerified(String token) {
        return extractClaim(token, claims -> claims.get("emailVerified", Boolean.class));
    }

    public boolean extractIsAccountEnabled(String token) {
        return extractClaim(token, claims -> claims.get("accountEnabled", Boolean.class));
    }

    private Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }


    private Claims extractAllClaims(String token) {
        try {
            return jwtParser.parseClaimsJws(token).getBody();
        } catch (JwtException e) {
            log.warn("Failed to parse JWT claims: {}", e.getMessage());
            throw e;
        }
    }
}