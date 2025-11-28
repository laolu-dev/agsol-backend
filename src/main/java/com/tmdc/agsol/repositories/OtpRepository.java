package com.tmdc.agsol.repositories;

import com.tmdc.agsol.enums.OtpType;
import com.tmdc.agsol.models.OtpEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OtpRepository extends JpaRepository<OtpEntity, String> {
    Optional<OtpEntity> findByEmailAndOtpCodeAndOtpType(
            String email, String otpCode, OtpType otpType);

    List<OtpEntity> findByEmailAndOtpType(String email, OtpType otpType);
}
