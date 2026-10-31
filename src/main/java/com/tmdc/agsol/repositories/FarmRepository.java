package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.Farm;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface FarmRepository extends JpaRepository<Farm, UUID> {
    List<Farm> findByFarmerId(UUID farmerId);

    List<Farm> findByFarmerIdOrderByCreatedAtDesc(UUID farmerId, Pageable pageable);

    // The pattern arrives with %, _ and \ already escaped, so they match literally
    @Query("SELECT f FROM Farm f WHERE f.farmer.id = :farmerId AND " +
            "(LOWER(f.farmName) LIKE :pattern ESCAPE '\\' OR " +
            "LOWER(f.farmLocation) LIKE :pattern ESCAPE '\\') " +
            "ORDER BY f.createdAt DESC")
    List<Farm> searchFarmerFarms(
            @Param("farmerId") UUID farmerId,
            @Param("pattern") String pattern,
            Pageable pageable
    );
}
