package com.tmdc.agsol.services;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.models.FarmEntity;
import com.tmdc.agsol.models.FarmerEntity;
import com.tmdc.agsol.dtos.FarmResponse;
import com.tmdc.agsol.dtos.RegisterFarmRequest;
import com.tmdc.agsol.repositories.AuthenticationRepository;
import com.tmdc.agsol.repositories.FarmRepository;
import com.tmdc.agsol.repositories.GeoFileRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class FarmService {
    private final FarmRepository farmRepository;
    private final AuthenticationRepository userRepository;
    private final GeoFileRepository geoFileRepository;

    public FarmService(FarmRepository farmRepository, AuthenticationRepository userRepository, GeoFileRepository geoFileRepository) {
        this.farmRepository = farmRepository;
        this.userRepository = userRepository;
        this.geoFileRepository = geoFileRepository;
    }

//    // Create Farm
//    @Transactional
//    public ApiResponse createFarm(String userEmail, RegisterFarmRequest request) {
//        Optional<FarmerEntity> userOptional = userRepository.findByEmail(userEmail);
//
//        if (userOptional.isEmpty()) {
//            return ApiResponse
//                    .builder()
//                    .error("User not found")
//                    .build();
//        }
//
//        FarmerEntity user = userOptional.get();
//
//        if (!user.isEmailVerified()) {
//            return ApiResponse
//                    .builder()
//                    .error("Please verify your email first")
//                    .build();
//        }
//
//        FarmEntity farm = FarmEntity.builder()
//                .name(request.name())
//                .location(request.location())
//                .owner(user)
//                .build();
//
//        FarmEntity savedFarm = farmRepository.save(farm);
//
//        return ApiResponse.builder()
//                .status(ApiResponseStatus.SUCCESS)
//                .message("Farm created successfully")
//                .data(mapToResponse(savedFarm))
//                .build();
//
//    }
//
//    // Get All Farms for User
//    public ApiResponse getAllFarmsByUser(String userEmail) {
//        Optional<FarmerEntity> userOptional = userRepository.findByEmail(userEmail);
//
//        if (userOptional.isEmpty()) {
//            return ApiResponse
//                    .builder()
//                    .error("User not found")
//                    .build();
//        }
//
//        FarmerEntity user = userOptional.get();
//
//        List<FarmEntity> farms = farmRepository.findByOwnerId(user.getId());
//
//        List<FarmResponse> farmResponses = farms.stream()
//                .map(this::mapToResponse)
//                .collect(Collectors.toList());
//
//        return ApiResponse.builder()
//                .status(ApiResponseStatus.SUCCESS)
//                .message("Farms retrieved successfully")
//                .data(farmResponses)
//                .build();
//    }
//
//    // Get Farm by ID
//    public ApiResponse getFarmById(Long farmId, String userEmail) {
//        Optional<FarmEntity> farmOptional = farmRepository.findById(farmId);
//        if (farmOptional.isEmpty()) {
//            return ApiResponse
//                    .builder()
//                    .error("Farm not found")
//                    .build();
//        }
//
//        FarmEntity farm = farmOptional.get();
//
//        // Verify ownership
//        if (!farm.getOwner().getEmail().equals(userEmail)) {
//            return ApiResponse
//                    .builder()
//                    .error("Unauthorized access to farm")
//                    .build();
//        }
//
//        return ApiResponse.success("Farm retrieved successfully", mapToResponse(farm));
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
//    // Delete Farm
//    @Transactional
//    public ApiResponse<Void> deleteFarm(Long farmId, String userEmail) {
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
//        farmRepository.delete(farm);
//
//        return ApiResponse.success("Farm deleted successfully");
//    }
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
//
////    // Get Farm Statistics
////    public ApiResponse<FarmStatisticsResponse> getFarmStatistics(Long farmId, String userEmail) {
////        Optional<FarmEntity> farmOptional = farmRepository.findById(farmId);
////        if (farmOptional.isEmpty()) {
////            return ApiResponse.error("Farm not found");
////        }
////
////        FarmEntity farm = farmOptional.get();
////
////        // Verify ownership
////        if (!farm.getOwner().getEmail().equals(userEmail)) {
////            return ApiResponse.fail("Unauthorized access to farm");
////        }
////
////        int totalFiles = farm.getFiles() != null ? farm.getFiles().size() : 0;
////        long totalFileSize = farm.getFiles() != null
////                ? farm.getFiles().stream()
////                .mapToLong(file -> file.getFileContent() != null ? file.getFileContent().length : 0)
////                .sum()
////                : 0;
////
////        FarmStatisticsResponse stats = new FarmStatisticsResponse(
////                farm.getId(),
////                farm.getName(),
////                totalFiles,
////                totalFileSize
////        );
////
////        return ApiResponse.success("Statistics retrieved successfully", stats);
////    }
////
//    // Helper method to map entity to response
//    private FarmResponse mapToResponse(FarmEntity farm) {
//        int fileCount = farm.getFiles() != null ? farm.getFiles().size() : 0;
//        String ownerName = farm.getOwner().getFirstName() + " " + farm.getOwner().getSurname();
//
//        return new FarmResponse(
//                farm.getId(),
//                farm.getName(),
//                farm.getLocation(),
//                farm.getOwner().getId(),
//                ownerName,
//                fileCount
//        );
//    }
}