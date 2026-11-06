package com.tmdc.agsol.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {
    @NotBlank
    private String secretKey;

    /**
     * Token validity duration
     * Example: 24h, 15m, 7d
     */
    private Long expirationTime;

    /** The "iss" claim on issued tokens; tokens without it are refused. */
    @NotBlank
    private String issuer = "agsol-backend";

    /** The "aud" claim on issued tokens; tokens without it are refused. */
    @NotBlank
    private String audience = "agsol-app";
}
