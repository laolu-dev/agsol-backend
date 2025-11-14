package com.tmdc.agsol.services;

import com.tmdc.agsol.models.MyUserEntity;
import com.tmdc.agsol.repositories.AuthenticationRepository;
import com.tmdc.agsol.repositories.FarmRepository;
import com.tmdc.agsol.repositories.GeoFileRepository;
import org.springframework.stereotype.Service;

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


    // Create Farm
//    @Transactional
    public FarmResponse createFarm(String userEmail, FarmRequest request) {
        MyUserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (!user.isEmailVerified()) {
            throw new RuntimeException("Please verify your email first");
        }

        FarmEntity farm = FarmEntity.builder()
                .name(request.getName())
                .location(request.getLocation())
                .owner(user)
                .build();

        FarmEntity savedFarm = farmRepository.save(farm);

        return mapToResponse(savedFarm);
    }

    // Get All Farms for User
    public List<FarmResponse> getAllFarmsByUser(String userEmail) {
        MyUserEntity user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new RuntimeException("User not found"));

        List<FarmEntity> farms = farmRepository.findByOwnerId(user.getId());

        return farms.stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    // Get Farm by ID
    public FarmResponse getFarmById(Long farmId, String userEmail) {
        FarmEntity farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new RuntimeException("Farm not found"));

        // Verify ownership
        if (!farm.getOwner().getEmail().equals(userEmail)) {
            throw new RuntimeException("Unauthorized access to farm");
        }

        return mapToResponse(farm);
    }


//    // Delete Farm
//    @Transactional
//    public void deleteFarm(Long farmId, String userEmail) {
//        FarmEntity farm = farmRepository.findById(farmId)
//                .orElseThrow(() -> new RuntimeException("Farm not found"));
//
//        // Verify ownership
//        if (!farm.getOwner().getEmail().equals(userEmail)) {
//            throw new RuntimeException("Unauthorized access to farm");
//        }
//
//        farmRepository.delete(farm);
//    }
//
//    // Search Farms
//    public List<FarmResponse> searchFarms(String userEmail, String searchTerm) {
//        MyUserEntity user = userRepository.findByEmail(userEmail)
//                .orElseThrow(() -> new RuntimeException("User not found"));
//
//        List<FarmEntity> farms = farmRepository.searchFarmsByOwner(user.
//    }

}