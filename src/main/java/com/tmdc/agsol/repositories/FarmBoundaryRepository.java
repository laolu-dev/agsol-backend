package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.FarmBoundaryFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface FarmBoundaryRepository extends JpaRepository<FarmBoundaryFile, UUID> {

    boolean existsByFarmId(UUID farmId);

    boolean existsByFilePath(String filePath);

    Optional<FarmBoundaryFile> findByIdAndFarmId(UUID id, UUID farmId);
}
