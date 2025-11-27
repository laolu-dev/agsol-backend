package com.tmdc.agsol.dtos;

import java.util.List;

public record FarmDTO(
        Long id,
        Long farmerId,
        String name,
        String location,
        List<GeoFileDTO> files
) {
}
