package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.OtpCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Modifying;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OtpRepository extends JpaRepository<OtpCode, UUID> {
    List<OtpCode> findByEmail(String email);

    Optional<OtpCode> findFirstByEmailOrderByCreatedAtDesc(String email);

    // Locks the code until the transaction ends, so concurrent guesses are counted one at a time
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM OtpCode o WHERE o.email = :email ORDER BY o.createdAt DESC LIMIT 1")
    Optional<OtpCode> findLatestByEmailForUpdate(@Param("email") String email);

    @Modifying
    @Query("DELETE FROM OtpCode o WHERE o.email = :email")
    void deleteByEmail(@Param("email") String email);

    @Modifying
    @Query("DELETE FROM OtpCode o WHERE o.expiresAt < :cutoff")
    void deleteByExpiresAtBefore(@Param("cutoff") Instant cutoff);
}
