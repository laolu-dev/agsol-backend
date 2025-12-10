package com.tmdc.agsol.dtos;

import java.time.LocalDateTime;
import java.util.UUID;

public record GeoFeatureDTO(
        UUID id,
        UUID geoFileId,
        String name,
        String description,
        String featureType,
        String geometry, // WKT or GeoJSON format
        String properties,
        LocalDateTime createdAt
) {
}
