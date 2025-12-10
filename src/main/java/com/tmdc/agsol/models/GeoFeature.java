package com.tmdc.agsol.models;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Geometry;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "geo_features", indexes = {
        @Index(name = "idx_geo_feature_geometry", columnList = "geometry"),
        @Index(name = "idx_geo_feature_file_id", columnList = "geo_file_id")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GeoFeature {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "geo_file_id", nullable = false)
    private GeoFile geoFile;

    private String name;

    @Column(length = 2000)
    private String description;

    @Column(name = "geometry", columnDefinition = "geometry(Geometry,4326)", nullable = false)
    private Geometry geometry;

    @JdbcTypeCode(value = SqlTypes.JSON)
    @Column(name = "properties", columnDefinition = "jsonb")
    private String properties;

    @Column(name = "feature_type")
    private String featureType; // Point, LineString, Polygon, etc.

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}