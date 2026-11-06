package com.tmdc.agsol.services;

import com.tmdc.agsol.config.JwtProperties;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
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

    private final SecretKey signingKey;
    private final JwtParser jwtParser;
    private final Long jwtExpiration;
    private final String issuer;
    private final String audience;

    public JwtService(JwtProperties properties) {
        byte[] keyBytes = Base64.getDecoder()
                .decode(properties.getSecretKey());

        if (keyBytes.length < 32) {
            throw new IllegalArgumentException(
                    "JWT secret key must be at least 256 bits (32 bytes) after Base64 decoding."
            );
        }

        this.signingKey = Keys.hmacShaKeyFor(keyBytes);

        this.issuer = properties.getIssuer();
        this.audience = properties.getAudience();
        // Tokens from another issuer or meant for another audience are refused, even when
        // signed with the same key
        this.jwtParser = Jwts.parser()
                .verifyWith(signingKey)
                .clockSkewSeconds(60)
                .requireIssuer(issuer)
                .requireAudience(audience)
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
                .issuer(issuer)
                .audience().add(audience).and()
                .subject(email)
                .claim("uid", userId.toString())
                // iat only has second precision; logout revocation needs milliseconds
                .claim(ISSUED_AT_MILLIS, now.toEpochMilli())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(jwtExpiration, ChronoUnit.HOURS)))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    /** What the auth filter needs from a token. */
    public record AccessToken(UUID userId, String email, Instant issuedAt) {
    }

    /**
     * Checks the signature and expiry, and reads the claims, in one parse. Throws
     * JwtException or IllegalArgumentException for any token that isn't valid.
     */
    public AccessToken parseAccessToken(String token) {
        Claims claims = extractAllClaims(token);
        // The parser allows 60 s of clock skew; tokens we issued expire exactly on time
        if (claims.getExpiration() == null || claims.getExpiration().before(new Date())) {
            throw new ExpiredJwtException(null, claims, "Token has expired");
        }
        return new AccessToken(userIdOf(claims), claims.getSubject(), issuedAtOf(claims));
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
        return extractClaim(token, JwtService::userIdOf);
    }

    private static UUID userIdOf(Claims claims) {
        String id = claims.get("uid", String.class);
        if (id == null) {
            throw new MalformedJwtException("Token has no uid claim");
        }
        return UUID.fromString(id);
    }

    public String extractEmail(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public Instant extractIssuedAt(String token) {
        return extractClaim(token, JwtService::issuedAtOf);
    }

    private static Instant issuedAtOf(Claims claims) {
        Long millis = claims.get(ISSUED_AT_MILLIS, Long.class);
        if (millis != null) {
            return Instant.ofEpochMilli(millis);
        }
        if (claims.getIssuedAt() == null) {
            throw new MalformedJwtException("Token has no issue time");
        }
        return claims.getIssuedAt().toInstant();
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
                .parseSignedClaims(token)
                .getPayload();
    }
}