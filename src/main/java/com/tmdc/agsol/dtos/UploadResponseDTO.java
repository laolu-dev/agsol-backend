package com.tmdc.agsol.dtos;

import java.util.UUID;

public record UploadResponseDTO(
        UUID fileId,
        String fileName,
        String fileType,
        Integer featureCount,
        String message
) {
}
