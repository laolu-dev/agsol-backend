package com.tmdc.agsol.services;

import com.tmdc.agsol.dtos.CreateFarmRequest;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.UnauthorizedException;
import com.tmdc.agsol.models.FarmEntity;
import com.tmdc.agsol.models.FarmerEntity;
import com.tmdc.agsol.repositories.AuthenticationRepository;
import com.tmdc.agsol.repositories.FarmRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.util.Optional;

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
    public FarmEntity createFarm(Long farmerId, CreateFarmRequest request) {
        Optional<FarmerEntity> userOptional = userRepository.findById(farmerId);
        if (userOptional.isEmpty()) {
            throw new NotFoundException("User not found");
        }

        FarmerEntity user = userOptional.get();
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
    public FarmEntity getFarmById(Long farmerId, Long farmId) {
        Optional<FarmerEntity> userOptional = userRepository.findById(farmerId);
        if (userOptional.isEmpty()) {
            throw new NotFoundException("User not found");
        }

        Optional<FarmEntity> farmOptional = farmRepository.findById(farmId);
        if (farmOptional.isEmpty()) {
            throw new NotFoundException("Farm not found");
        }

        return farmOptional.get();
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

    //    // Update Farm
//    @Transactional
//    public ApiResponse<FarmResponse> updateFarm(Long farmId, String userEmail, RegisterFarmRequest request) {
//        Optional<FarmEntity> farmOptional = farmRepository.findById(farmId);
//        if (farmOptional.isEmpty()) {
//            return ApiResponse.error("Farm not found");
//        }
//
//        FarmEntity farm = farmOptional.get();
//
//        // Verify ownership
//        if (!farm.getOwner().getEmail().equals(userEmail)) {
//            return ApiResponse.fail("Unauthorized access to farm");
//        }
//
//        farm.setName(request.name());
//        farm.setLocation(request.location());
//
//        FarmEntity updatedFarm = farmRepository.save(farm);
//
//        return ApiResponse.success("Farm updated successfully", mapToResponse(updatedFarm));
//    }
//
    // Delete Farm
    @Transactional
    public void deleteFarm(Long farmerId, Long farmId) {
        Optional<FarmerEntity> userOptional = userRepository.findById(farmerId);
        if (userOptional.isEmpty()) {
            throw new NotFoundException("User not found");
        }

        Optional<FarmEntity> farmOptional = farmRepository.findById(farmId);
        if (farmOptional.isEmpty()) {
            throw new NotFoundException("Farm not found");
        }

        farmRepository.delete(farmOptional.get());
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