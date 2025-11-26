package com.tmdc.agsol.services;

import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.models.FarmEntity;
import com.tmdc.agsol.models.GeoFileEntity;
import com.tmdc.agsol.repositories.FarmRepository;
import com.tmdc.agsol.repositories.GeoFileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class GeoFileService {
    private final GeoFileRepository geoFileRepository;
    private final FarmRepository farmRepository;

    public GeoFileService(
            GeoFileRepository geoFileRepository,
            FarmRepository farmRepository
    ) {
        this.farmRepository = farmRepository;
        this.geoFileRepository = geoFileRepository;
    }

    @Transactional
    public GeoFileEntity uploadFile(Long farmId, MultipartFile file) throws IOException {
        FarmEntity farm = farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));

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

    @Transactional
    public void deleteFile(Long fileId) {
        GeoFileEntity file = geoFileRepository.findById(fileId)
                .orElseThrow(() -> new NotFoundException("GeoFile not found"));

        geoFileRepository.delete(file);
    }

    // TODO: Implement Pagination
    public List<GeoFileEntity> getFilesByFarm(Long farmId) {
        return geoFileRepository.findByFarmId(farmId);
    }


    private String getFileExtension(String filename) {
        if (filename == null) return "";
        int lastDot = filename.lastIndexOf('.');
        return (lastDot == -1) ? "" : filename.substring(lastDot + 1);
    }
}