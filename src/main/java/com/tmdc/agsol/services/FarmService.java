package com.tmdc.agsol.services;

import com.tmdc.agsol.config.LogMasking;
import com.tmdc.agsol.config.AppHelper;
import com.tmdc.agsol.dtos.FarmDTO;
import com.tmdc.agsol.exception.ForbiddenException;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.UnauthorizedException;
import com.tmdc.agsol.exception.ValidationException;
import com.tmdc.agsol.events.StoredFilesDeleted;
import com.tmdc.agsol.models.Farm;
import com.tmdc.agsol.models.Farmer;
import com.tmdc.agsol.repositories.FarmerRepository;
import com.tmdc.agsol.repositories.FarmBoundaryRepository;
import com.tmdc.agsol.repositories.FarmRepository;
import com.tmdc.agsol.requests.CreateFarmRequest;
import com.tmdc.agsol.requests.UpdateFarmRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class FarmService {
    private final FarmRepository farmRepository;
    private final FarmBoundaryRepository boundaryRepository;
    private final FarmerRepository userRepository;
    private final AppHelper helper;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transaction;

    // Create Farm (always owned by the logged-in farmer)
    @Transactional
    public FarmDTO createFarm(CreateFarmRequest request, UUID farmerId) {
        Farmer user = userRepository.findById(farmerId)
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
        log.info("Farm '{}' created by user: {}", farm.getFarmName(), LogMasking.email(user.getEmail()));

        return helper.mapToFarmDTO(farm);
    }

    // Get one of the farmer's farms
    @Transactional(readOnly = true)
    public FarmDTO getFarmById(UUID farmId, UUID farmerId) {
        return helper.mapToFarmDTO(getOwnedFarm(farmId, farmerId));
    }

    // Get All Farms for a Specific Farmer
    @Transactional(readOnly = true)
    public List<FarmDTO> getFarmsByFarmerId(UUID farmerId, Pageable pageable) {
        return farmRepository.findByFarmerIdOrderByCreatedAtDesc(farmerId, pageable)
                .stream()
                .map(helper::mapToFarmDTO)
                .toList();
    }

    // Update Farm
    @Transactional
    public FarmDTO updateFarm(UUID farmId, UpdateFarmRequest request, UUID farmerId) {
        Farm farm = getOwnedFarm(farmId, farmerId);

        farm.setFarmName(request.farmName());
        farm.setFarmLocation(request.farmLocation());

        // Flush now so @PreUpdate sets updatedAt before the response is built
        farmRepository.saveAndFlush(farm);
        log.info("Farm '{}' updated by farmer: {}", farm.getFarmName(), farmerId);

        return helper.mapToFarmDTO(farm);
    }

    // Delete Farm, then its stored boundary files once the delete has committed and the
    // database connection is released (storage calls can be slow)
    public void deleteFarm(UUID farmId, UUID farmerId) {
        List<String> storedFiles = transaction.execute(status -> {
            // Locked, so a boundary being recorded concurrently can't break the delete
            Farm farm = requireOwner(farmRepository.findByIdForUpdate(farmId), farmerId);

            // A few statements, rather than loading every file row and deleting each
            List<String> paths = boundaryRepository.findFilePathsByFarmId(farmId);
            boundaryRepository.deleteAllByFarmId(farmId);
            farmRepository.deleteFarmById(farmId);

            log.info("Farm '{}' deleted by farmer: {}", farm.getFarmName(), farmerId);
            return paths;
        });

        eventPublisher.publishEvent(new StoredFilesDeleted(storedFiles));
    }

    // Search User's Farms
    @Transactional(readOnly = true)
    public List<FarmDTO> searchMyFarms(UUID farmerId, String query, Pageable pageable) {
        if (query == null || query.trim().isEmpty()) {
            throw new ValidationException("Enter a search query!");
        }
        if (query.length() > 100) {
            throw new ValidationException("Search query must be at most 100 characters");
        }

        // Escape LIKE wildcards so "%" or "_" in a query match literally instead of everything
        String escaped = query.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");

        return farmRepository.searchFarmerFarms(farmerId, "%" + escaped + "%", pageable)
                .stream()
                .map(helper::mapToFarmDTO)
                .toList();
    }

    /** A farm that doesn't exist is 404; one that belongs to another farmer is 403. */
    private Farm getOwnedFarm(UUID farmId, UUID farmerId) {
        return requireOwner(farmRepository.findById(farmId), farmerId);
    }

    private static Farm requireOwner(Optional<Farm> found, UUID farmerId) {
        Farm farm = found.orElseThrow(() -> new NotFoundException("Farm not found"));

        if (!farm.getFarmer().getId().equals(farmerId)) {
            throw new ForbiddenException("You don't have permission to access this farm");
        }

        return farm;
    }
}
