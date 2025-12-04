package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.Farmer;
import com.tmdc.agsol.models.VerificationToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface VerificationTokenRepository extends JpaRepository<VerificationToken, String> {

    Optional<VerificationToken> findByToken(String token);

    Optional<VerificationToken> findByFarmerAndUsedFalse(Farmer farmer);

    void deleteByExpiryDateBefore(LocalDateTime now);

    void deleteByFarmer(Farmer farmer);
}