package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.MyUserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AuthenticationRepository extends JpaRepository<MyUserEntity, Long> {
    Optional<MyUserEntity> findByEmail(String email);

    boolean existsByEmail(String email);
}
