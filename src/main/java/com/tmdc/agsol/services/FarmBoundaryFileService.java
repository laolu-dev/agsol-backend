package com.tmdc.agsol.services;

import com.tmdc.agsol.config.AppHelper;
import com.tmdc.agsol.dtos.FarmBoundaryFileDTO;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.ResourceAlreadyExistsException;
import com.tmdc.agsol.exception.UnauthorizedException;
import com.tmdc.agsol.exception.ValidationException;
import com.tmdc.agsol.models.Farm;
import com.tmdc.agsol.models.FarmBoundaryFile;
import com.tmdc.agsol.models.Farmer;
import com.tmdc.agsol.repositories.FarmBoundaryRepository;
import com.tmdc.agsol.repositories.FarmRepository;
import com.tmdc.agsol.repositories.FarmerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class FarmBoundaryFileService {
    private static final long MAX_FILE_SIZE = 50 * 1024 * 1024;
    private static final Map<String, Set<String>> ALLOWED_FILE_TYPES = Map.of(
            "geojson", Set.of(
                    "application/geo+json",
                    "application/json"
            ),
            "kml", Set.of(
                    "application/vnd.google-earth.kml+xml"
            ),
            "zip", Set.of(
                    "application/zip",
                    "application/x-zip-compressed"
            ),
            // shapefiles should only be accepted as ZIP
            "shp", Set.of(
                    "application/zip",
                    "application/x-zip-compressed"
            )
    );

    private final FarmBoundaryRepository repository;
    private final FarmRepository farmRepository;
    private final FarmerRepository userRepository;
    private final CloudStorageService storageService;
    private final AppHelper helper;

    @Transactional
    public FarmBoundaryFileDTO uploadFile(UUID farmId, MultipartFile file, UUID farmerId) throws IOException {
        // Validate file
        validateFile(file);

        // Get and authorize farm access
        Farm farm = getFarmOrThrow(farmId);
        Farmer user = getUserOrThrow(farmerId);
        validateFarmAccess(farm, user, "upload boundaries");

        // Check if farm already has a boundary
        if (repository.existsByFarmId(farmId)) {
            throw new ResourceAlreadyExistsException(
                    "This farm already has a boundary file. Please delete the existing one first."
            );
        }

        String originalFilename = file.getOriginalFilename();
        String fileType = detectFileType(originalFilename);
        String storagePath = generateStoragePath(farmId, originalFilename);

        try {
            // Upload to Supabase Storage using Byte Array
            String publicUrl = storageService.upload(
                    file.getBytes(),
                    storagePath,
                    file.getContentType()
            );

            log.info("Successfully uploaded {} to Supabase with path: {}",
                    originalFilename, storagePath);

            // Save metadata
            FarmBoundaryFile farmBoundaryFile = FarmBoundaryFile.builder()
                    .fileName(extractFileName(originalFilename))
                    .originalFileName(originalFilename)
                    .fileType(fileType)
                    .fileSize(file.getSize())
                    .filePath(storagePath)
                    .contentType(file.getContentType())
                    .filePath(publicUrl)
                    .farm(farm)
                    .build();

            FarmBoundaryFile saved = repository.save(farmBoundaryFile);
            log.info(
                    "Farm boundary created for farm: {} by user: {}",
                    farmId,
                    user.getEmail()
            );

            return helper.mapToFarmBoundaryDTO(saved);

        } catch (Exception e) {
            log.error("Failed to upload boundary file for farm: {}", farmId, e);
            // Attempt to clean up storage if metadata save fails
            try {
                storageService.delete(storagePath);
            } catch (Exception cleanupEx) {
                log.error("Failed to cleanup storage after upload failure", cleanupEx);
            }
            throw new RuntimeException("Failed to upload boundary file: " + e.getMessage(), e);
        }
    }

    public byte[] downloadFile(UUID farmId, UUID fileId, UUID farmerId) {
        FarmBoundaryFile boundary = getFarmBoundaryFileOrThrow(fileId);

        // Verify the file belongs to the specified farm
        if (!boundary.getFarm().getId().equals(farmId)) {
            throw new ValidationException("Boundary file does not belong to the specified farm");
        }

        Farm farm = boundary.getFarm();
        Farmer currentUser = getUserOrThrow(farmerId);

        // Authorization: Farm owner, or admin/moderator can download
        validateFarmAccess(farm, currentUser, "download boundaries");

        try {
            byte[] fileData = storageService.download(boundary.getFilePath());

            log.info("File '{}' downloaded by user: {}",
                    boundary.getOriginalFileName(), currentUser.getEmail());

            return fileData;

        } catch (Exception e) {
            log.error("Failed to download file: {}", boundary.getFilePath(), e);
            throw new RuntimeException("Failed to download boundary file: " + e.getMessage(), e);
        }
    }

//    public String getDownloadUrl(UUID farmId, UUID fileId, UUID farmerId) {
//        FarmBoundaryFile boundary = repository.findById(fileId)
//                .orElseThrow(() -> new NotFoundException("Boundary file not found"));
//
//        if (!boundary.getFarm().getId().equals(farmId)) {
//            throw new ValidationException("Boundary file does not belong to the specified farm");
//        }
//
//        Farm farm = boundary.getFarm();
//        Farmer currentUser = getUserOrThrow(farmerId);
//        validateFarmAccess(farm, currentUser, "download boundaries");
//
//        try {
//            // Generate signed URL valid for 1 hour
//            String signedUrl = storageService.generateSignedUrl(
//                    boundary.getFilePath(),
//                    3600 // 1 hour in seconds
//            );
//
//            log.info("Generated download URL for file: {} for user: {}",
//                    boundary.getOriginalFileName(), currentUser.getEmail());
//
//            return signedUrl;
//
//        } catch (Exception e) {
//            log.error("Failed to generate download URL for file: {}", boundary.getFilePath(), e);
//            throw new RuntimeException("Failed to generate download URL: " + e.getMessage(), e);
//        }
//    }

    @Transactional(readOnly = true)
    public FarmBoundaryFileDTO getFileById(UUID fileId, UUID farmerId) {
        FarmBoundaryFile boundary = repository.findById(fileId)
                .orElseThrow(() -> new NotFoundException("Boundary file not found"));

        getUserOrThrow(farmerId);

        // Anyone can view, but validate the farm still exists
        if (boundary.getFarm() == null) {
            throw new NotFoundException("Associated farm no longer exists");
        }

        return helper.mapToFarmBoundaryDTO(boundary);
    }

    @Transactional
    public void deleteFile(UUID farmId, UUID fileId, UUID farmerId) {
        FarmBoundaryFile boundary = repository.findById(fileId)
                .orElseThrow(() -> new NotFoundException("Boundary file not found"));

        // Verify the file belongs to the specified farm
        if (!boundary.getFarm().getId().equals(farmId)) {
            throw new ValidationException("Boundary file does not belong to the specified farm");
        }

        Farm farm = boundary.getFarm();
        Farmer currentUser = getUserOrThrow(farmerId);

        // Authorization: Only farm owner can delete
        if (!farm.getFarmer().getId().equals(farmerId)) {
            throw new UnauthorizedException(
                    "You don't have permission to delete boundaries for this farm"
            );
        }

        try {
            // Delete from Supabase Storage first
            storageService.delete(boundary.getFilePath());
            log.info("Deleted file from storage: {}", boundary.getFilePath());

            // Then delete metadata from database
            repository.delete(boundary);
            log.info("Farm boundary deleted for farm: {} by user: {}",
                    farmId, currentUser.getEmail());

        } catch (Exception e) {
            log.error("Failed to delete boundary file: {}", boundary.getFilePath(), e);
            throw new RuntimeException("Failed to delete boundary file: " + e.getMessage(), e);
        }
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("File cannot be empty");
        }

        // File size check
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ValidationException(
                    String.format(
                            "File size exceeds maximum allowed size of %d MB",
                            MAX_FILE_SIZE / (1024 * 1024)
                    )
            );
        }

        String filename = file.getOriginalFilename();
        if (filename == null || !filename.contains(".")) {
            throw new ValidationException("Invalid file name");
        }

        String extension = getFileExtension(filename);
        String contentType = file.getContentType();

        if (!isValidFileType(extension, contentType)) {
            throw new ValidationException(
                    String.format(
                            "Invalid file type. Extension '%s' does not match content type '%s'",
                            extension,
                            contentType
                    )
            );
        }
    }

    private boolean isValidFileType(String extension, String contentType) {
        if (contentType == null) {
            return false;
        }

        Set<String> allowedMimeTypes = ALLOWED_FILE_TYPES.get(extension);
        return allowedMimeTypes != null && allowedMimeTypes.contains(contentType);
    }

    private String getFileExtension(String filename) {
        return filename.substring(filename.lastIndexOf('.') + 1).toLowerCase();
    }

    private void validateFarmAccess(Farm farm, Farmer user, String action) {
        // Farm owner can always access
        if (farm.getFarmer().getId().equals(user.getId())) {
            return;
        }

        throw new UnauthorizedException(
                "You don't have permission to " + action + " for this farm"
        );
    }

    private String detectFileType(String filename) {
        if (filename == null) return "unknown";
        String lowerFilename = filename.toLowerCase();

        if (lowerFilename.endsWith(".geojson")) return "geojson";
        if (lowerFilename.endsWith(".kml")) return "kml";
        if (lowerFilename.endsWith(".zip")) return "shp";
        if (lowerFilename.endsWith(".shp")) return "shp";

        return "unknown";
    }

    private String extractFileName(String filename) {
        if (filename == null) return "unknown";
        int dotIndex = filename.lastIndexOf('.');
        return dotIndex > 0 ? filename.substring(0, dotIndex) : filename;
    }

    private String generateStoragePath(UUID farmId, String originalFilename) {
        return String.format("farm-boundaries/%s/%s_%s",
                farmId,
                UUID.randomUUID(),
                originalFilename
        );
    }

    private FarmBoundaryFile getFarmBoundaryFileOrThrow(UUID farmBoundaryId) {
        return repository.findById(farmBoundaryId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));
    }


    private Farm getFarmOrThrow(UUID farmId) {
        return farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));
    }

    private Farmer getUserOrThrow(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }
}