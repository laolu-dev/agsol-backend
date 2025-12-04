package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.Farmer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface AuthenticationRepository extends JpaRepository<Farmer, UUID> {
    Optional<Farmer> findByEmail(String email);

    boolean existsByEmail(String email);
}
