package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.Farm;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FarmRepository extends JpaRepository<Farm, UUID> {
    List<Farm> findByFarmerId(UUID farmerId);

    Optional<Farm> findByIdAndFarmerId(UUID id, UUID farmerId);

    @Query("SELECT f FROM Farm f WHERE " +
            "LOWER(f.farmName) LIKE LOWER(CONCAT('%', :searchQuery, '%')) OR " +
            "LOWER(f.farmLocation) LIKE LOWER(CONCAT('%', :searchQuery, '%'))")
    List<Farm> searchFarmsByFarmNameOrFarmLocation(@Param("searchQuery") String searchQuery);

    @Query("SELECT f FROM Farm f WHERE f.farmer.id = :farmerId AND " +
            "(LOWER(f.farmName) LIKE LOWER(CONCAT('%', :searchQuery, '%')) OR " +
            "LOWER(f.farmLocation) LIKE LOWER(CONCAT('%', :searchQuery, '%')))")
    List<Farm> searchFarmsByFarmerIdAndSearchQuery(
            @Param("farmerId") UUID farmerId,
            @Param("searchQuery") String searchQuery
    );
}
