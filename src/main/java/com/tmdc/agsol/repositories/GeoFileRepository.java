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
//
//    @Query(value = """
//            SELECT * FROM geo_files
//            WHERE ST_Intersects(bounding_box, ST_MakeEnvelope(:minX, :minY, :maxX, :maxY, 4326))
//            """, nativeQuery = true)
//    List<GeoFile> findFilesIntersectingBounds(
//            @Param("minX") double minX,
//            @Param("minY") double minY,
//            @Param("maxX") double maxX,
//            @Param("maxY") double maxY
//    );
//
//    @Query(value = """
//            SELECT * FROM geo_files
//            WHERE ST_DWithin(
//                bounding_box::geography,
//                ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography,
//                :meters
//            )
//            """, nativeQuery = true)
//    List<GeoFile> findFilesNearPoint(
//            @Param("longitude") double longitude,
//            @Param("latitude") double latitude,
//            @Param("meters") double meters
//    );
}
