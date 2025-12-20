package com.tmdc.agsol.config;

import com.tmdc.agsol.dtos.FarmBoundaryFileDTO;
import com.tmdc.agsol.dtos.FarmDTO;
import com.tmdc.agsol.dtos.FarmerDTO;
import com.tmdc.agsol.models.Farm;
import com.tmdc.agsol.models.FarmBoundaryFile;
import com.tmdc.agsol.models.Farmer;
import lombok.NoArgsConstructor;
import org.springframework.context.annotation.Configuration;

@Configuration
@NoArgsConstructor
public class AppHelper {
    public FarmBoundaryFileDTO mapToFarmBoundaryDTO(FarmBoundaryFile file) {
        return new FarmBoundaryFileDTO(
                file.getId(),
                file.getFarm().getId(),
                file.getFileSize(),
                file.getFileName(),
                file.getFileType(),
                file.getFilePath(),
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
                farmer.getFarms()
                        .stream()
                        .map(this::mapToFarmDTO)
                        .toList()
        );
    }


}
