package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.FarmEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface FarmRepository extends JpaRepository<FarmEntity, UUID> {
    List<FarmEntity> findByOwnerId(UUID farmerId);

    @Query("SELECT f FROM FarmEntity f WHERE f.owner.id = :ownerId AND " +
            "(LOWER(f.name) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
            "LOWER(f.location) LIKE LOWER(CONCAT('%', :search, '%')))")
    List<FarmEntity> searchFarmsByOwner(@Param("ownerId") UUID farmerId,
                                        @Param("search") String search);
}
