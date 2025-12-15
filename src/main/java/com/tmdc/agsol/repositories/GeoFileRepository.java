package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.GeoFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface GeoFileRepository extends JpaRepository<GeoFile, UUID> {
    List<GeoFile> findByFileType(String fileType);

    Optional<GeoFile> findByOriginalFileName(String originalFileName);

    List<GeoFile> findByFarmId(UUID farmId);
}
