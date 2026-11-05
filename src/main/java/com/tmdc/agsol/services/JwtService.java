package com.tmdc.agsol.services;

import com.tmdc.agsol.config.JwtProperties;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import java.util.function.Function;

@Slf4j
@Service
public class JwtService {
    private static final String ISSUED_AT_MILLIS = "iat_ms";

    private final Key signingKey;
    private final JwtParser jwtParser;
    private final Long jwtExpiration;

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

    public String generateAccessToken(UUID userId, String email) {
        Instant now = Instant.now();

        return Jwts.builder()
                .setSubject(email)
                .claim("uid", userId.toString())
                // iat only has second precision; logout revocation needs milliseconds
                .claim(ISSUED_AT_MILLIS, now.toEpochMilli())
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(jwtExpiration, ChronoUnit.HOURS)))
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
    }

    public boolean isTokenValid(String token) {
        try {
            extractAllClaims(token);
            return !isTokenExpired(token);
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Invalid JWT: {}", e.getMessage());
            return false;
        }
    }

    public UUID extractUserId(String token) {
        String id = extractClaim(token, claims -> claims.get("uid", String.class));
        if (id == null) {
            throw new MalformedJwtException("Token has no uid claim");
        }
        return UUID.fromString(id);
    }

    public String extractEmail(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public Instant extractIssuedAt(String token) {
        return extractClaim(token, claims -> {
            Long millis = claims.get(ISSUED_AT_MILLIS, Long.class);
            return millis != null ? Instant.ofEpochMilli(millis) : claims.getIssuedAt().toInstant();
        });
    }

    public Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    public <T> T extractClaim(String token, Function<Claims, T> resolver) {
        return resolver.apply(extractAllClaims(token));
    }

    private boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    private Claims extractAllClaims(String token) {
        return jwtParser
                .parseClaimsJws(token)
                .getBody();
    }
}