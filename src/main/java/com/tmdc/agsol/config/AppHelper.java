package com.tmdc.agsol.config;

import com.tmdc.agsol.dtos.FarmBoundaryDTO;
import com.tmdc.agsol.dtos.FarmDTO;
import com.tmdc.agsol.dtos.FarmerDTO;
import com.tmdc.agsol.models.Farm;
import com.tmdc.agsol.models.FarmBoundary;
import com.tmdc.agsol.models.Farmer;
import lombok.NoArgsConstructor;
import org.springframework.context.annotation.Configuration;

@Configuration
@NoArgsConstructor
public class AppHelper {
    public FarmBoundaryDTO mapToFarmBoundaryDTO(FarmBoundary file) {
        return new FarmBoundaryDTO(
                file.getId(),
                file.getFarm().getId(),
                file.getFileName(),
                file.getFileType(),
                file.getFilePath(),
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
                        .toList()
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
                farmer.getCreatedAt(),
                farmer.getFarms()
                        .stream()
                        .map(this::mapToFarmDTO)
                        .toList()
        );
    }


}
