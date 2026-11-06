package com.tmdc.agsol.services;

import com.tmdc.agsol.config.JwtProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTests {
    private static final byte[] KEY = new byte[32];
    private static final byte[] OTHER_KEY = "another-32-byte-secret-key-12345".getBytes();

    private static JwtService service(byte[] key, long hours) {
        JwtProperties properties = new JwtProperties();
        properties.setSecretKey(Base64.getEncoder().encodeToString(key));
        properties.setExpirationTime(hours);
        return new JwtService(properties);
    }

    private static String token(byte[] key, Instant issuedAt, Instant expiresAt) {
        return Jwts.builder()
                .issuer("agsol-backend")
                .audience().add("agsol-app").and()
                .subject("ada@example.com")
                .claim("uid", UUID.randomUUID().toString())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(Keys.hmacShaKeyFor(key), Jwts.SIG.HS256)
                .compact();
    }

    @Test
    void issuedTokensRoundTrip() {
        JwtService jwt = service(KEY, 1);
        UUID id = UUID.randomUUID();
        Instant before = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        String token = jwt.generateAccessToken(id, "ada@example.com");

        assertThat(jwt.isTokenValid(token)).isTrue();
        assertThat(jwt.extractUserId(token)).isEqualTo(id);
        assertThat(jwt.extractEmail(token)).isEqualTo("ada@example.com");
        // Millisecond issue time, needed for logout revocation
        assertThat(jwt.extractIssuedAt(token)).isBetween(before, Instant.now());
        assertThat(jwt.extractExpiration(token).toInstant())
                .isCloseTo(before.plus(Duration.ofHours(1)), org.assertj.core.api.Assertions.within(5, ChronoUnit.SECONDS));
    }

    @Test
    void expiredTokensAreRejected() {
        Instant now = Instant.now();
        String expired = token(KEY, now.minus(2, ChronoUnit.HOURS), now.minus(1, ChronoUnit.HOURS));

        assertThat(service(KEY, 1).isTokenValid(expired)).isFalse();
    }

    @Test
    void tokensSignedWithAnotherKeyOrAlteredAreRejected() {
        Instant now = Instant.now();
        JwtService jwt = service(KEY, 1);

        assertThat(jwt.isTokenValid(token(OTHER_KEY, now, now.plusSeconds(3600)))).isFalse();

        String valid = jwt.generateAccessToken(UUID.randomUUID(), "ada@example.com");
        String[] parts = valid.split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"eve@example.com\",\"uid\":\"x\"}".getBytes());
        assertThat(jwt.isTokenValid(parts[0] + "." + forgedPayload + "." + parts[2])).isFalse();

        assertThat(jwt.isTokenValid("not-a-token")).isFalse();
    }

    @Test
    void olderTokensWithoutMillisecondsFallBackToIssuedAt() {
        Instant issuedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        String older = token(KEY, issuedAt, issuedAt.plusSeconds(3600));

        assertThat(service(KEY, 1).extractIssuedAt(older)).isEqualTo(issuedAt);
    }

    @Test
    void tokensWithoutOurIssuerAndAudienceAreRejected() {
        Instant now = Instant.now();
        JwtService jwt = service(KEY, 1);
        java.util.function.Function<io.jsonwebtoken.JwtBuilder, String> sign = builder -> builder
                .subject("ada@example.com")
                .claim("uid", UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(KEY), Jwts.SIG.HS256)
                .compact();

        // Issued before this check existed
        assertThat(jwt.isTokenValid(sign.apply(Jwts.builder()))).isFalse();
        assertThat(jwt.isTokenValid(sign.apply(Jwts.builder()
                .issuer("someone-else").audience().add("agsol-app").and()))).isFalse();
        assertThat(jwt.isTokenValid(sign.apply(Jwts.builder()
                .issuer("agsol-backend").audience().add("another-app").and()))).isFalse();
        assertThat(jwt.isTokenValid(sign.apply(Jwts.builder()
                .issuer("agsol-backend").audience().add("agsol-app").and()))).isTrue();
    }

    @Test
    void keysShorterThan256BitsAreRefused() {
        assertThatThrownBy(() -> service(new byte[16], 1)).isInstanceOf(IllegalArgumentException.class);
    }
}
