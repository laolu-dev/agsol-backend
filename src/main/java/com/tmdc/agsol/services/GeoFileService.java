package com.tmdc.agsol.services;

import com.tmdc.agsol.dtos.GeoFileDTO;
import com.tmdc.agsol.exception.BadRequestException;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.models.FarmEntity;
import com.tmdc.agsol.models.GeoFileEntity;
import com.tmdc.agsol.repositories.FarmRepository;
import com.tmdc.agsol.repositories.GeoFileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GeoFileService {
    private final GeoFileRepository geoFileRepository;
    private final FarmRepository farmRepository;

    @Transactional
    public GeoFileDTO uploadFile(UUID farmId, MultipartFile file) throws IOException {
        FarmEntity farm = getFarmOrThrow(farmId);

        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded file is empty or missing");
        }

        String filename = Objects.requireNonNull(file.getOriginalFilename());
        String fileType = getFileExtension(filename);

        GeoFileEntity geoFile = GeoFileEntity.builder()
                .farm(farm)
                .filename(filename)
                .fileType(fileType)
                .fileContent(file.getBytes())
                .uploadedAt(LocalDateTime.now())
                .build();

        return mapToDto(geoFileRepository.save(geoFile));
    }

    @Transactional
    public void deleteFile(UUID fileId) {
        GeoFileEntity file = getFileOrThrow(fileId);
        geoFileRepository.delete(file);
    }

    // TODO: Implement Pagination
    public List<GeoFileDTO> getFilesByFarm(UUID farmId) {
        return geoFileRepository.findByFarmId(farmId)
                .stream()
                .map(this::mapToDto)
                .toList();
    }

    private FarmEntity getFarmOrThrow(UUID farmId) {
        return farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));
    }

    private GeoFileEntity getFileOrThrow(UUID fileId) {
        return geoFileRepository.findById(fileId)
                .orElseThrow(() -> new NotFoundException("GeoFile not found"));
    }


    private String getFileExtension(String filename) {
        String ext = StringUtils.getFilenameExtension(filename);
        return ext == null ? "" : ext.toLowerCase();
    }

    private GeoFileDTO mapToDto(GeoFileEntity file) {
        return new GeoFileDTO(
                file.getId(),
                file.getFilename(),
                file.getFileType(),
                file.getFileContent(),
                file.getUploadedAt()
        );
    }
}