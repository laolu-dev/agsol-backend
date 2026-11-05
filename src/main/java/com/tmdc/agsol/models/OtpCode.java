package com.tmdc.agsol.models;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "otp_code")
public class OtpCode {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String email;

    /** Plaintext; only rows issued before codes were hashed have it. Dropped in a later migration. */
    @Column(length = 6)
    private String otpCode;

    /** HMAC of the email and code (OtpService.hash) */
    @Column(length = 64)
    private String codeHash;

    @Column(nullable = false)
    private int attempts;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private boolean verified;

    private Instant verifiedAt;

    @PrePersist
    public void prePersist() {
        verified = false;
        attempts = 0;
        createdAt = Instant.now();
        expiresAt = createdAt.plusSeconds(300);
    }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }
}
