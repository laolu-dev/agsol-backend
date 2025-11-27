package com.tmdc.agsol.services;

import com.tmdc.agsol.dtos.CreateFarmRequest;
import com.tmdc.agsol.dtos.UpdateFarmRequest;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.UnauthorizedException;
import com.tmdc.agsol.models.FarmEntity;
import com.tmdc.agsol.models.FarmerEntity;
import com.tmdc.agsol.repositories.AuthenticationRepository;
import com.tmdc.agsol.repositories.FarmRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

@Service
public class FarmService {
    private final FarmRepository farmRepository;
    private final AuthenticationRepository userRepository;

    public FarmService(
            FarmRepository farmRepository,
            AuthenticationRepository userRepository
    ) {
        this.farmRepository = farmRepository;
        this.userRepository = userRepository;
    }

    // Create Farm
    @Transactional
    public FarmEntity createFarm(CreateFarmRequest request) {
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

        return farmRepository.save(farm);
    }

    // Get Farm by ID
    public FarmEntity getFarmById(Long farmId) {
        return farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));
    }

    // Get All Farms for User
//    public List<FarmEntity> getAllFarmsByUser(Long farmerId) {
//        Optional<FarmerEntity> userOptional = userRepository.findById(farmerId);
//
//        if (userOptional.isEmpty()) {
//            throw new NotFoundException("User not found");
//        }
//
//        FarmerEntity user = userOptional.get();
//        return farmRepository.findByOwnerId(user.getId());
//    }
//

    // Update Farm
    @Transactional
    public FarmEntity updateFarm(Long farmId, UpdateFarmRequest request) {
        FarmEntity farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));

        farm.setName(request.farmName());
        farm.setLocation(request.farmLocation());

        return farmRepository.save(farm);
    }

    // Delete Farm
    @Transactional
    public void deleteFarm(Long farmId) {
        FarmEntity farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));

        farmRepository.delete(farm);
    }
//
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
}