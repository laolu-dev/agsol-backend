package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.Farm;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FarmRepository extends JpaRepository<Farm, UUID> {
    List<Farm> findByFarmerId(UUID farmerId);

    @Modifying
    @Query("DELETE FROM Farm f WHERE f.id = :id")
    void deleteFarmById(@Param("id") UUID id);

    @Modifying
    @Query("DELETE FROM Farm f WHERE f.farmer.id = :farmerId")
    void deleteAllByFarmerId(@Param("farmerId") UUID farmerId);

    // Locks the farm until the transaction ends, so two uploads can't both pass the one-boundary check
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM Farm f WHERE f.id = :id")
    Optional<Farm> findByIdForUpdate(@Param("id") UUID id);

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
