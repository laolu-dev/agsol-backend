package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.GeoFileEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface GeoFileRepository extends JpaRepository<GeoFileEntity, UUID> {
    List<GeoFileEntity> findByFarmId(UUID farmId);
}
