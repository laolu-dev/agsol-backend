package com.tmdc.agsol.models;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Geometry;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "geo_files")
public class GeoFile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(name = "geometry", columnDefinition = "geometry(Geometry,4326)")
    private Geometry geometry;

    @Column(name = "file_type", nullable = false)
    private String fileType; // SHP, GEOJSON, KML

    @Column(name = "original_file_name")
    private String originalFileName;

    @JdbcTypeCode(value = SqlTypes.JSON)
    @Column(name = "properties", columnDefinition = "jsonb")
    private String properties; // Store feature properties as JSON

    @Column(name = "feature_count")
    private Integer featureCount;

    @Column(name = "bounding_box", columnDefinition = "geometry(Polygon,4326)")
    private Geometry boundingBox;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "farm_id", nullable = false)
    private Farm farm;
}
