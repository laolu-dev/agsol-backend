package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.FarmerEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface AuthenticationRepository extends JpaRepository<FarmerEntity, UUID> {
    Optional<FarmerEntity> findByEmail(String email);

    boolean existsByEmail(String email);
}
