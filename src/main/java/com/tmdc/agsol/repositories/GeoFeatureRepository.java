package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.GeoFeature;
import com.tmdc.agsol.models.GeoFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface GeoFeatureRepository extends JpaRepository<GeoFeature, UUID> {

    List<GeoFeature> findByGeoFile(GeoFile geoFile);

    List<GeoFeature> findByGeoFileId(UUID geoFileId);

    List<GeoFeature> findByFeatureType(String featureType);

    void deleteByGeoFileId(UUID geoFileId);

//    @Query(value = """
//        SELECT * FROM geo_features
//        WHERE ST_Intersects(geometry, ST_MakeEnvelope(:minX, :minY, :maxX, :maxY, 4326))
//        """, nativeQuery = true)
//    List<GeoFeature> findFeaturesIntersectingBounds(
//            @Param("minX") double minX,
//            @Param("minY") double minY,
//            @Param("maxX") double maxX,
//            @Param("maxY") double maxY
//    );
//
//    @Query(value = """
//        SELECT * FROM geo_features
//        WHERE ST_DWithin(
//            geometry::geography,
//            ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography,
//            :meters
//        )
//        ORDER BY ST_Distance(
//            geometry::geography,
//            ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography
//        )
//        """, nativeQuery = true)
//    List<GeoFeature> findFeaturesNearPoint(
//            @Param("longitude") double longitude,
//            @Param("latitude") double latitude,
//            @Param("meters") double meters
//    );
//
//    @Query(value = """
//        SELECT * FROM geo_features
//        WHERE ST_Contains(geometry, ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326))
//        """, nativeQuery = true)
//    List<GeoFeature> findFeaturesContainingPoint(
//            @Param("longitude") double longitude,
//            @Param("latitude") double latitude
//    );
//
//    @Query(value = """
//        SELECT f1.* FROM geo_features f1
//        INNER JOIN geo_features f2 ON f1.id != f2.id
//        WHERE f2.id = :featureId
//        AND ST_Intersects(f1.geometry, f2.geometry)
//        """, nativeQuery = true)
//    List<GeoFeature> findFeaturesIntersectingFeature(@Param("featureId") Long featureId);
}