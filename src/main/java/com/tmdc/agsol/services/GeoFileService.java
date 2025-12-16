package com.tmdc.agsol.services;

import com.tmdc.agsol.dtos.GeoFileDTO;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.models.Farm;
import com.tmdc.agsol.models.GeoFile;
import com.tmdc.agsol.repositories.FarmRepository;
import com.tmdc.agsol.repositories.GeoFileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class GeoFileService {
    private final GeoFileRepository geoFileRepository;
    private final FarmRepository farmRepository;
    private final GeoFileStorageService storageService;

    @Transactional
    public GeoFileDTO uploadFile(UUID farmId, MultipartFile file) throws IOException {
        String filename = file.getOriginalFilename();
        String fileType = detectType(file.getOriginalFilename());
        String storagePath = "uploads/" + UUID.randomUUID() + "/" + file.getOriginalFilename();
        Farm farm = getFarmOrThrow(farmId);

        // Upload to Supabase Storage
        storageService.upload(
                file.getBytes(),
                storagePath,
                file.getContentType()
        );

        log.info("Successfully uploaded {} to Supabase with path {}", filename, storagePath);

        // Save metadata
        GeoFile geoFile = new GeoFile();
        geoFile.setName(filename.substring(0, filename.lastIndexOf('.')));
        geoFile.setOriginalFileName(file.getOriginalFilename());
        geoFile.setFileType(fileType);
        geoFile.setStoragePath(storagePath);
        geoFile.setFarm(farm);

        return mapToDto(geoFileRepository.save(geoFile));
    }

    private String detectType(String filename) {
        if (filename == null) return "unknown";
        if (filename.endsWith(".geojson")) return "geojson";
        if (filename.endsWith(".kml")) return "kml";
        if (filename.endsWith(".zip")) return "shp";
        return "unknown";
    }

    public GeoFile getFileById(UUID id) {
        return geoFileRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("GeoFile not found with id: " + id));
    }

    @Transactional
    public void deleteFile(UUID farmId, UUID fileId) {
        Farm farm = getFarmOrThrow(farmId);
        geoFileRepository.deleteById(fileId);
    }


    private Farm getFarmOrThrow(UUID farmId) {
        return farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));
    }

    private GeoFileDTO mapToDto(GeoFile file) {
        return new GeoFileDTO(
                file.getId(),
                file.getFarm().getId(),
                file.getName(),
                file.getFileType(),
                file.getOriginalFileName(),
                file.getCreatedAt()
        );
    }
}