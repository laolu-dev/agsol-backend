package com.tmdc.agsol.dtos;

import org.locationtech.jts.geom.Geometry;

import java.time.LocalDateTime;
import java.util.UUID;

public record GeoFileDTO(
        UUID id,
        UUID farmId,
        String name,
        String fileType,
        String originalFileName,
        String description,
        Geometry geometry,
        Geometry boundaryBox,
        Integer featureCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
