package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.GeoFileEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface GeoFileRepository extends JpaRepository<GeoFileEntity, Long> {
    List<GeoFileEntity> findByFarmId(Long farmId);
}
