package com.tmdc.agsol.dtos;

public record FarmResponse(
        Long id,
        String name,
        String location,
        Long ownerId,
        String ownerName,
        int fileCount
) {
}
