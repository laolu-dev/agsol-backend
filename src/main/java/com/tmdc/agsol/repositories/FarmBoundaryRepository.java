package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.FarmBoundaryFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FarmBoundaryRepository extends JpaRepository<FarmBoundaryFile, UUID> {

    boolean existsByFarmId(UUID farmId);

    boolean existsByFilePath(String filePath);

    @Query("SELECT b.filePath FROM FarmBoundaryFile b WHERE b.filePath IN :paths")
    List<String> findExistingFilePaths(@Param("paths") Collection<String> paths);

    @Query("SELECT b.filePath FROM FarmBoundaryFile b WHERE b.farm.id = :farmId")
    List<String> findFilePathsByFarmId(@Param("farmId") UUID farmId);

    @Query("SELECT b.filePath FROM FarmBoundaryFile b WHERE b.farm.farmer.id = :farmerId")
    List<String> findFilePathsByFarmerId(@Param("farmerId") UUID farmerId);

    @Modifying
    @Query("DELETE FROM FarmBoundaryFile b WHERE b.farm.id = :farmId")
    void deleteAllByFarmId(@Param("farmId") UUID farmId);

    @Modifying
    @Query("DELETE FROM FarmBoundaryFile b WHERE b.farm.id IN (SELECT f.id FROM Farm f WHERE f.farmer.id = :farmerId)")
    void deleteAllByFarmerId(@Param("farmerId") UUID farmerId);

    Optional<FarmBoundaryFile> findByIdAndFarmId(UUID id, UUID farmId);
}
