package com.tmdc.agsol.services;

import com.tmdc.agsol.config.AppHelper;
import com.tmdc.agsol.dtos.FarmDTO;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.UnauthorizedException;
import com.tmdc.agsol.exception.ValidationException;
import com.tmdc.agsol.models.Farm;
import com.tmdc.agsol.models.Farmer;
import com.tmdc.agsol.repositories.AuthenticationRepository;
import com.tmdc.agsol.repositories.FarmRepository;
import com.tmdc.agsol.requests.CreateFarmRequest;
import com.tmdc.agsol.requests.UpdateFarmRequest;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class FarmService {
    private final FarmRepository farmRepository;
    private final AuthenticationRepository userRepository;
    private final AppHelper helper;

    // Create Farm
    @Transactional
    public FarmDTO createFarm(@Valid CreateFarmRequest request) {
        Farmer user = userRepository.findById(request.farmerId())
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (!user.isEmailVerified()) {
            throw new UnauthorizedException("Email must be verified before creating a farm");
        }

        if (!user.isAccountEnabled()) {
            throw new UnauthorizedException("Account is disabled");
        }

        Farm farm = Farm.builder()
                .farmName(request.farmName())
                .farmLocation(request.farmLocation())
                .farmer(user)
                .build();

        farmRepository.save(farm);
        log.info("Farm '{}' created by user: {}", farm.getFarmName(), user.getEmail());

        return helper.mapToFarmDTO(farm);
    }

    // Get Farm by ID (Public - anyone can view)
    public FarmDTO getFarmById(UUID farmId) {
        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));

        return helper.mapToFarmDTO(farm);
    }

//    // Get All Farms (Public - with pagination)
//    public Page<FarmDTO> getFarmsByFarmerId(int page, int size, String sortBy, String sortDir) {
//        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name())
//                ? Sort.by(sortBy).ascending()
//                : Sort.by(sortBy).descending();
//
//        Pageable pageable = PageRequest.of(page, size, sort);
//
//        return farmRepository.findAll(pageable)
//                .map(helper::mapToFarmDTO);
//    }

    // Get All Farms for a Specific Farmer
    public List<FarmDTO> getFarmsByFarmerId(UUID farmerId) {
        if (!userRepository.existsById(farmerId)) {
            throw new NotFoundException("User not found");
        }

        return farmRepository.findByFarmerId(farmerId)
                .stream()
                .map(helper::mapToFarmDTO)
                .toList();
    }

    // Update Farm
    @Transactional
    public FarmDTO updateFarm(UUID farmId, @Valid UpdateFarmRequest request) {
        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));

        Farmer user = userRepository.findById(request.farmerId())
                .orElseThrow(() -> new NotFoundException("No such user found"));

        // Authorization: Only farm owner can update
        if (!farm.getFarmer().getId().equals(user.getId())) {
            throw new UnauthorizedException("You don't have permission to update this farm");
        }

        farm.setFarmName(request.farmName());
        farm.setFarmLocation(request.farmLocation());
        farm.setUpdatedAt(Instant.now());

        farmRepository.save(farm);
        log.info("Farm '{}' updated by user: {}", farm.getFarmName(), user.getEmail());

        return helper.mapToFarmDTO(farm);
    }

    // Delete Farm
    @Transactional
    public void deleteFarm(UUID farmId, UUID farmerId) {
        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));

        Farmer currentUser = userRepository.findById(farmerId)
                .orElseThrow(() -> new NotFoundException("No such user found"));

        // Authorization: Only farm owner can delete
        if (!farm.getFarmer().getId().equals(farmerId)) {
            throw new UnauthorizedException("You don't have permission to delete this farm");
        }

        farmRepository.delete(farm);
        log.info("Farm '{}' deleted by user: {}", farm.getFarmName(), currentUser.getEmail());
    }

    // Search User's Farms
    public List<FarmDTO> searchMyFarms(UUID farmerId, String query) {
        if (query == null || query.trim().isEmpty()) {
            throw new ValidationException("Enter a search query!");
        }

        Farmer user = userRepository.findById(farmerId)
                .orElseThrow(() -> new NotFoundException("User not found"));

        return farmRepository.searchFarmsByFarmerIdAndSearchQuery(user.getId(), query)
                .stream()
                .map(helper::mapToFarmDTO)
                .toList();
    }

}