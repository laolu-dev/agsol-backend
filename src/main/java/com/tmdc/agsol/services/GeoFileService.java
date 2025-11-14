package com.tmdc.agsol.services;

import com.tmdc.agsol.models.FarmEntity;
import com.tmdc.agsol.models.GeoFileEntity;
import com.tmdc.agsol.repositories.FarmRepository;
import com.tmdc.agsol.repositories.GeoFileRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class GeoFileService {
    private final GeoFileRepository geoFileRepository;

    private final FarmRepository farmRepository;

    public GeoFileService(GeoFileRepository geoFileRepository, FarmRepository farmRepository) {
        this.farmRepository = farmRepository;
        this.geoFileRepository = geoFileRepository;
    }

    public GeoFileEntity uploadFile(Long farmId, MultipartFile file) throws IOException {
        FarmEntity farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new RuntimeException("Farm not found"));

        String filename = file.getOriginalFilename();
        String fileType = getFileExtension(filename);

        GeoFileEntity geoFile = GeoFileEntity.builder()
                .farm(farm)
                .filename(filename)
                .fileType(fileType)
                .fileContent(file.getBytes())
                .uploadedAt(LocalDateTime.now())
                .build();

        return geoFileRepository.save(geoFile);
    }

    public List<GeoFileEntity> getFilesByFarm(Long farmId) {
        return geoFileRepository.findByFarmId(farmId);
    }

    public Optional<GeoFileEntity> getFile(Long fileId) {
        return geoFileRepository.findById(fileId);
    }

    private String getFileExtension(String filename) {
        if (filename == null) return "";
        int lastDot = filename.lastIndexOf('.');
        return (lastDot == -1) ? "" : filename.substring(lastDot + 1);
    }
}