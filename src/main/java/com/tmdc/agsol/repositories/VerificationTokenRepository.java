package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.Farmer;
import com.tmdc.agsol.models.VerificationToken;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VerificationTokenRepository extends JpaRepository<VerificationToken, UUID> {

    Optional<VerificationToken> findByToken(String token);

    Optional<VerificationToken> findByFarmerAndUsedFalse(Farmer farmer);

    Optional<VerificationToken> findFirstByFarmerOrderByCreatedAtDesc(Farmer farmer);

    @Modifying
    @Query("DELETE FROM VerificationToken v WHERE v.farmer = :farmer AND v.used = false")
    void deleteUnusedTokensByFarmer(@Param("farmer") Farmer farmer);

    @Modifying
    @Query("DELETE FROM VerificationToken v WHERE v.farmer = :farmer")
    void deleteAllByFarmer(@Param("farmer") Farmer farmer);

    @Modifying
    @Transactional
    @Query("DELETE FROM VerificationToken v WHERE v.expiredAt < :cutoff")
    void deleteByExpiredAtBefore(@Param("cutoff") Instant cutoff);
}