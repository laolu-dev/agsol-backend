package com.tmdc.agsol.records;

public record FarmResponse(
        Long id,
        String name,
        String location,
        Long ownerId,
        String ownerName,
        int fileCount
) {
}
