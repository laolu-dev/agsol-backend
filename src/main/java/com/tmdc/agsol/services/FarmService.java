package com.tmdc.agsol.services;

import com.tmdc.agsol.dtos.CreateFarmRequest;
import com.tmdc.agsol.dtos.FarmDTO;
import com.tmdc.agsol.dtos.GeoFileDTO;
import com.tmdc.agsol.dtos.UpdateFarmRequest;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.UnauthorizedException;
import com.tmdc.agsol.models.FarmEntity;
import com.tmdc.agsol.models.FarmerEntity;
import com.tmdc.agsol.models.GeoFileEntity;
import com.tmdc.agsol.repositories.AuthenticationRepository;
import com.tmdc.agsol.repositories.FarmRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FarmService {
    private final FarmRepository farmRepository;
    private final AuthenticationRepository userRepository;

    // Create Farm
    @Transactional
    public FarmDTO createFarm(CreateFarmRequest request) {
        FarmerEntity user = userRepository.findById(request.farmerId())
                .orElseThrow(() -> new NotFoundException("Farmer not found"));

        if (!user.isEmailVerified()) {
            throw new UnauthorizedException("Please verify your email first");
        }

        FarmEntity farm = FarmEntity.builder()
                .name(request.farmName())
                .location(request.farmLocation())
                .owner(user)
                .build();

        farmRepository.save(farm);
        return mapToDto(farm);
    }

    // Get Farm by ID
    public FarmDTO getFarmById(Long farmId) {
        FarmEntity farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));

        return mapToDto(farm);
    }

    // Get All Farms for User
    public List<FarmDTO> getFarmsByFarmerId(Long farmerId) {
        if (!userRepository.existsById(farmerId)) {
            throw new NotFoundException("Farmer not found");
        }

        return farmRepository.findByOwnerId(farmerId)
                .stream()
                .map(this::mapToDto)
                .toList();
    }


    // Update Farm
    @Transactional
    public FarmDTO updateFarm(Long farmId, UpdateFarmRequest request) {
        FarmEntity farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));

        farm.setName(request.farmName());
        farm.setLocation(request.farmLocation());

        farmRepository.save(farm);
        return mapToDto(farm);
    }

    // Delete Farm
    @Transactional
    public void deleteFarm(Long farmId) {
        if (!farmRepository.existsById(farmId)) {
            throw new NotFoundException("Farm not found");
        }

        farmRepository.deleteById(farmId);
    }

//    // Search Farms
//    public ApiResponse<List<FarmResponse>> searchFarms(String userEmail, String searchTerm) {
//        Optional<FarmerEntity> userOptional = userRepository.findByEmail(userEmail);
//        if (userOptional.isEmpty()) {
//            return ApiResponse.error("User not found");
//        }
//
//        FarmerEntity user = userOptional.get();
//
//        List<FarmEntity> farms = farmRepository.searchFarmsByOwner(user.getId(), searchTerm);
//
//        List<FarmResponse> farmResponses = farms.stream()
//                .map(this::mapToResponse)
//                .collect(Collectors.toList());
//
//        return ApiResponse.success("Search completed successfully", farmResponses);
//    }

    private FarmDTO mapToDto(FarmEntity farm) {
        return new FarmDTO(
                farm.getId(),
                farm.getOwner().getId(),
                farm.getName(),
                farm.getLocation(),
                farm.getFiles()
                        .stream()
                        .map(this::mapToGeoFileDto)
                        .toList()
        );
    }

    private GeoFileDTO mapToGeoFileDto(GeoFileEntity file) {
        return new GeoFileDTO(
                file.getId(),
                file.getFarm().getId(),
                file.getFilename(),
                file.getFileType(),
                file.getFileContent(),
                file.getUploadedAt()
        );
    }
}