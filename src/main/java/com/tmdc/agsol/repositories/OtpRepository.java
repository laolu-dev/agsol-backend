package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.OtpCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OtpRepository extends JpaRepository<OtpCode, String> {
    Optional<OtpCode> findByEmailAndOtpCode(String email, String otpCode);

    List<OtpCode> findByEmail(String email);

    @Modifying
    void deleteByExpiresAtBefore(Instant expiresAt);
}
