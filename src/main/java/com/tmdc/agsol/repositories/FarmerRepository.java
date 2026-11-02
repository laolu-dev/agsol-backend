package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.Farmer;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface FarmerRepository extends JpaRepository<Farmer, UUID> {
    Optional<Farmer> findByEmail(String email);

    // Serialises code and verification-email requests for one account, so a double-click sends one email
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM Farmer f WHERE f.email = :email")
    Optional<Farmer> findByEmailForUpdate(@Param("email") String email);

    boolean existsByEmail(String email);
}
