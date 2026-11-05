package com.tmdc.agsol.config;

import com.tmdc.agsol.dtos.FarmBoundaryFileDTO;
import com.tmdc.agsol.dtos.FarmDTO;
import com.tmdc.agsol.dtos.FarmerDTO;
import com.tmdc.agsol.models.Farm;
import com.tmdc.agsol.models.FarmBoundaryFile;
import com.tmdc.agsol.models.Farmer;
import com.tmdc.agsol.services.CloudStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AppHelper {
    private final CloudStorageService storageService;

    public FarmBoundaryFileDTO mapToFarmBoundaryDTO(FarmBoundaryFile file) {
        return new FarmBoundaryFileDTO(
                file.getId(),
                file.getFarm().getId(),
                file.getFileSize(),
                file.getFileName(),
                file.getFileType(),
                // The row holds the storage key; clients have always been given the public URL
                storageService.getPublicUrl(file.getFilePath()),
                file.getContentType(),
                file.getOriginalFileName(),
                file.getUploadedAt()
        );
    }

    public FarmDTO mapToFarmDTO(Farm farm) {
        return new FarmDTO(
                farm.getId(),
                farm.getFarmer().getId(),
                farm.getFarmName(),
                farm.getFarmLocation(),
                farm.getStatus(),
                farm.getFiles()
                        .stream()
                        .map(this::mapToFarmBoundaryDTO)
                        .toList(),
                farm.getCreatedAt(),
                farm.getUpdatedAt()
        );
    }

    public FarmerDTO mapToFarmerDTO(Farmer farmer) {
        return mapToFarmerDTO(farmer, true);
    }

    // Without farms, the farmer's farms and files are never loaded
    public FarmerDTO mapToFarmerDTO(Farmer farmer, boolean includeFarms) {
        return new FarmerDTO(
                farmer.getId(),
                farmer.getStatus(),
                farmer.getEmail(),
                farmer.getFirstName(),
                farmer.getLastName(),
                farmer.isEmailVerified(),
                farmer.isAccountEnabled(),
                farmer.getImageUrl(),
                farmer.getCreatedAt(),
                includeFarms
                        ? farmer.getFarms().stream().map(this::mapToFarmDTO).toList()
                        : null
        );
    }


}
