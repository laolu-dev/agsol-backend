package com.tmdc.agsol.dtos;

import java.util.List;
import java.util.UUID;

public record FarmDTO(
        UUID id,
        String name,
        String location,
        List<GeoFileDTO> files
) {
}
