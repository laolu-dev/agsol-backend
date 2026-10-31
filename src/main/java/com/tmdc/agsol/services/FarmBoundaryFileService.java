package com.tmdc.agsol.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tmdc.agsol.config.AppHelper;
import com.tmdc.agsol.dtos.FarmBoundaryFileDTO;
import com.tmdc.agsol.events.StoredFilesDeleted;
import com.tmdc.agsol.exception.ForbiddenException;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.exception.ResourceAlreadyExistsException;
import com.tmdc.agsol.exception.ValidationException;
import com.tmdc.agsol.models.Farm;
import com.tmdc.agsol.models.FarmBoundaryFile;
import com.tmdc.agsol.repositories.FarmBoundaryRepository;
import com.tmdc.agsol.repositories.FarmRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class FarmBoundaryFileService {
    private static final long MAX_FILE_SIZE = 50 * 1024 * 1024;
    private static final int MAX_STORED_NAME_LENGTH = 100;

    /** Accepted extensions and the content type each is stored and served with. */
    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "geojson", "application/geo+json",
            "json", "application/geo+json",
            "kml", "application/vnd.google-earth.kml+xml",
            // shapefiles are only accepted zipped, since a .shp needs its .shx and .dbf
            "zip", "application/zip"
    );

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final FarmBoundaryRepository repository;
    private final FarmRepository farmRepository;
    private final CloudStorageService storageService;
    private final ApplicationEventPublisher eventPublisher;
    private final AppHelper helper;

    public record DownloadedFile(byte[] content, String fileName, String contentType) {
    }

    @Transactional
    public FarmBoundaryFileDTO uploadFile(UUID farmId, MultipartFile file, UUID farmerId) throws IOException {
        Farm farm = getOwnedFarm(farmId, farmerId);

        // Check if farm already has a boundary
        if (repository.existsByFarmId(farmId)) {
            throw new ResourceAlreadyExistsException(
                    "This farm already has a boundary file. Please delete the existing one first."
            );
        }

        String extension = validateFile(file);
        byte[] content = file.getBytes();
        validateContent(extension, content);

        String originalFilename = file.getOriginalFilename();
        String contentType = CONTENT_TYPES.get(extension);
        String storagePath = generateStoragePath(farmId, originalFilename);

        storageService.upload(content, storagePath, contentType);
        log.info("Uploaded boundary file for farm {} to {}", farmId, storagePath);

        try {
            FarmBoundaryFile saved = repository.saveAndFlush(FarmBoundaryFile.builder()
                    .fileName(extractFileName(originalFilename))
                    .originalFileName(originalFilename)
                    .fileType(extension.equals("zip") ? "shp" : extension.equals("kml") ? "kml" : "geojson")
                    .fileSize(file.getSize())
                    .filePath(storagePath)
                    .contentType(contentType)
                    .farm(farm)
                    .build());

            return helper.mapToFarmBoundaryDTO(saved);
        } catch (RuntimeException e) {
            // The row didn't save, so don't leave the uploaded file behind
            try {
                storageService.delete(storagePath);
            } catch (RuntimeException cleanupEx) {
                log.error("Failed to clean up {} after a failed save", storagePath, cleanupEx);
            }
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public DownloadedFile downloadFile(UUID farmId, UUID fileId, UUID farmerId) {
        FarmBoundaryFile boundary = getOwnedFile(farmId, fileId, farmerId);
        byte[] content = storageService.download(boundary.getFilePath());

        return new DownloadedFile(content, boundary.getOriginalFileName(), boundary.getContentType());
    }

    // Delete the row, then the stored file once the delete has committed
    @Transactional
    public void deleteFile(UUID farmId, UUID fileId, UUID farmerId) {
        FarmBoundaryFile boundary = getOwnedFile(farmId, fileId, farmerId);

        boundary.getFarm().getFiles().remove(boundary);
        repository.delete(boundary);
        eventPublisher.publishEvent(new StoredFilesDeleted(List.of(boundary.getFilePath())));

        log.info("Boundary file {} deleted from farm {}", fileId, farmId);
    }

    /** Returns the file's extension once the file passes the basic checks. */
    private String validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("File cannot be empty");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ValidationException(String.format(
                    "File size exceeds maximum allowed size of %d MB", MAX_FILE_SIZE / (1024 * 1024)));
        }

        String filename = file.getOriginalFilename();
        if (filename == null || !filename.contains(".")) {
            throw new ValidationException("Invalid file name");
        }

        String extension = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (extension.equals("shp")) {
            throw new ValidationException("Upload shapefiles as a .zip containing the .shp, .shx and .dbf files");
        }
        if (!CONTENT_TYPES.containsKey(extension)) {
            throw new ValidationException("Unsupported file type. Upload a GeoJSON, KML or zipped shapefile.");
        }

        // The browser's content type is unreliable (often empty or application/octet-stream
        // for these formats), so the content itself is checked instead
        return extension;
    }

    private void validateContent(String extension, byte[] content) {
        boolean valid = switch (extension) {
            case "geojson", "json" -> isGeoJson(content);
            case "kml" -> isKml(content);
            case "zip" -> isZippedShapefile(content);
            default -> false;
        };

        if (!valid) {
            throw new ValidationException("The file's contents don't match its ." + extension + " extension");
        }
    }

    private static boolean isGeoJson(byte[] content) {
        try {
            JsonNode root = OBJECT_MAPPER.readTree(content);
            return root != null && root.isObject() && root.path("type").isTextual();
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean isKml(byte[] content) {
        String start = new String(content, 0, Math.min(content.length, 2048), StandardCharsets.UTF_8);
        return start.toLowerCase(Locale.ROOT).contains("<kml");
    }

    private static boolean isZippedShapefile(byte[] content) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.getName().toLowerCase(Locale.ROOT).endsWith(".shp")) {
                    return true;
                }
            }
            return false;
        } catch (IOException e) {
            return false;
        }
    }

    private String extractFileName(String filename) {
        int dotIndex = filename.lastIndexOf('.');
        return dotIndex > 0 ? filename.substring(0, dotIndex) : filename;
    }

    // Only safe characters reach the storage path, whatever the client sent
    private String generateStoragePath(UUID farmId, String originalFilename) {
        String safeName = originalFilename.replaceAll("[^A-Za-z0-9._-]", "_");
        if (safeName.length() > MAX_STORED_NAME_LENGTH) {
            safeName = safeName.substring(safeName.length() - MAX_STORED_NAME_LENGTH);
        }

        return String.format("farm-boundaries/%s/%s_%s", farmId, UUID.randomUUID(), safeName);
    }

    /** A farm that doesn't exist is 404; one that belongs to another farmer is 403. */
    private Farm getOwnedFarm(UUID farmId, UUID farmerId) {
        Farm farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));

        if (!farm.getFarmer().getId().equals(farmerId)) {
            throw new ForbiddenException("You don't have permission to access this farm");
        }

        return farm;
    }

    private FarmBoundaryFile getOwnedFile(UUID farmId, UUID fileId, UUID farmerId) {
        getOwnedFarm(farmId, farmerId);
        return repository.findByIdAndFarmId(fileId, farmId)
                .orElseThrow(() -> new NotFoundException("Boundary file not found"));
    }
}
