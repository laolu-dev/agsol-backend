package com.tmdc.agsol.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tmdc.agsol.dtos.GeoFileDTO;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.models.Farm;
import com.tmdc.agsol.models.GeoFeature;
import com.tmdc.agsol.models.GeoFile;
import com.tmdc.agsol.repositories.FarmRepository;
import com.tmdc.agsol.repositories.GeoFeatureRepository;
import com.tmdc.agsol.repositories.GeoFileRepository;
import de.micromata.opengis.kml.v_2_2_0.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.geotools.api.data.FileDataStore;
import org.geotools.api.data.FileDataStoreFinder;
import org.geotools.api.feature.simple.SimpleFeature;
import org.geotools.data.simple.SimpleFeatureCollection;
import org.geotools.data.simple.SimpleFeatureIterator;
import org.geotools.geojson.feature.FeatureJSON;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class GeoFileService {
    private final GeoFileRepository geoFileRepository;
    private final FarmRepository farmRepository;
    private final GeoFeatureRepository geoFeatureRepository;
    private final ObjectMapper objectMapper;
    private final GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);

    @Transactional
    public GeoFileDTO uploadFile(UUID farmId, MultipartFile file) throws Exception {
        String filename = file.getOriginalFilename();
        String fileType = determineFileType(filename);
        Farm farm = getFarmOrThrow(farmId);

        log.info("Processing {} file: {}", fileType, filename);

        GeoFile geoFile = new GeoFile();
        geoFile.setOriginalFileName(filename);
        geoFile.setFileType(fileType);
        geoFile.setFarm(farm);
        geoFile.setName(filename.substring(0, filename.lastIndexOf('.')));

        List<GeoFeature> features = switch (fileType) {
            case "SHP" -> processShapefile(file, geoFile);
            case "GEOJSON" -> processGeoJSON(file, geoFile);
            case "KML" -> processKML(file, geoFile);
            default -> throw new IllegalArgumentException("Unsupported file type: " + filename);
        };

        geoFile.setFeatureCount(features.size());
        if (!features.isEmpty()) {
            geoFile.setBoundingBox(calculateBoundingBox(features));
        }

        GeoFile savedFile = geoFileRepository.save(geoFile);

        features.forEach(feature -> feature.setGeoFile(savedFile));
        geoFeatureRepository.saveAll(features);

        log.info("Successfully processed {} features from {}", features.size(), filename);

        return mapToDto(savedFile);
    }

    public String exportFileAsGeoJSON(UUID fileId) throws Exception {
        List<GeoFeature> features = geoFeatureRepository.findByGeoFileId(fileId);

        Map<String, Object> featureCollection = new HashMap<>();
        featureCollection.put("type", "FeatureCollection");

        List<Map<String, Object>> geoJsonFeatures = new ArrayList<>();
        for (GeoFeature feature : features) {
            Map<String, Object> geoJsonFeature = new HashMap<>();
            geoJsonFeature.put("type", "Feature");
            geoJsonFeature.put("geometry", feature.getGeometry());

            Map<String, Object> props = feature.getProperties() != null
                    ? objectMapper.readValue(feature.getProperties(), Map.class)
                    : new HashMap<>();
            props.put("id", feature.getId());
            props.put("name", feature.getName());
            props.put("description", feature.getDescription());
            geoJsonFeature.put("properties", props);

            geoJsonFeatures.add(geoJsonFeature);
        }

        featureCollection.put("features", geoJsonFeatures);
        return objectMapper.writeValueAsString(featureCollection);
    }

    public GeoFile getFileById(UUID id) {
        return geoFileRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("GeoFile not found with id: " + id));
    }

    public List<GeoFile> getAllFiles() {
        return geoFileRepository.findAll();
    }

    public List<GeoFeature> getFeaturesByFileId(UUID fileId) {
        return geoFeatureRepository.findByGeoFileId(fileId);
    }

    @Transactional
    public void deleteFile(UUID id) {
        geoFeatureRepository.deleteByGeoFileId(id);
        geoFileRepository.deleteById(id);
    }


    private Farm getFarmOrThrow(UUID farmId) {
        return farmRepository.findById(farmId)
                .orElseThrow(() -> new NotFoundException("Farm not found"));
    }

    private String determineFileType(String filename) {
        if (filename == null) throw new IllegalArgumentException("Filename cannot be null");

        String lower = filename.toLowerCase();
        if (lower.endsWith(".shp") || lower.endsWith(".zip")) return "SHP";
        if (lower.endsWith(".geojson") || lower.endsWith(".json")) return "GEOJSON";
        if (lower.endsWith(".kml")) return "KML";

        throw new IllegalArgumentException("Unsupported file type: " + filename);
    }

    private List<GeoFeature> processShapefile(MultipartFile file, GeoFile geoFile) throws Exception {
        List<GeoFeature> features = new ArrayList<>();
        Path tempDir = Files.createTempDirectory("shp_upload_");

        try {
            if (file.getOriginalFilename().endsWith(".zip")) {
                unzipShapefile(file.getInputStream(), tempDir);
            } else {
                Path shpFile = tempDir.resolve(file.getOriginalFilename());
                Files.copy(file.getInputStream(), shpFile);
            }

            File shpFile = findShapefileInDirectory(tempDir);

            FileDataStore dataStore = FileDataStoreFinder.getDataStore(shpFile);
            SimpleFeatureCollection collection = dataStore.getFeatureSource().getFeatures();

            try (SimpleFeatureIterator iterator = collection.features()) {
                while (iterator.hasNext()) {
                    SimpleFeature simpleFeature = iterator.next();
                    GeoFeature geoFeature = convertSimpleFeatureToGeoFeature(simpleFeature, geoFile);
                    if (geoFeature != null) {
                        features.add(geoFeature);
                    }
                }
            }

            dataStore.dispose();

        } finally {
            deleteDirectory(tempDir);
        }

        return features;
    }

    private List<GeoFeature> processGeoJSON(MultipartFile file, GeoFile geoFile) throws Exception {
        List<GeoFeature> features = new ArrayList<>();
        FeatureJSON featureJSON = new FeatureJSON();

        try (InputStream is = file.getInputStream()) {
            Object parsed = featureJSON.readFeatureCollection(is);
            if (parsed instanceof SimpleFeatureCollection collection) {
                try (SimpleFeatureIterator iterator = collection.features()) {
                    while (iterator.hasNext()) {
                        SimpleFeature simpleFeature = iterator.next();
                        GeoFeature geoFeature = convertSimpleFeatureToGeoFeature(simpleFeature, geoFile);
                        if (geoFeature != null) {
                            features.add(geoFeature);
                        }
                    }
                }
            }
        }

        return features;
    }

    private List<GeoFeature> processKML(MultipartFile file, GeoFile geoFile) throws Exception {
        List<GeoFeature> features = new ArrayList<>();

        Kml kml = Kml.unmarshal(file.getInputStream());
        Feature kmlFeature = kml.getFeature();

        if (kmlFeature instanceof Document) {
            extractFeaturesFromDocument((Document) kmlFeature, features, geoFile);
        } else if (kmlFeature instanceof Folder) {
            extractFeaturesFromFolder((Folder) kmlFeature, features, geoFile);
        } else if (kmlFeature instanceof Placemark) {
            GeoFeature geoFeature = convertPlacemarkToGeoFeature((Placemark) kmlFeature, geoFile);
            if (geoFeature != null) {
                features.add(geoFeature);
            }
        }

        return features;
    }

    private void extractFeaturesFromDocument(Document document, List<GeoFeature> features, GeoFile geoFile) {
        for (Feature feature : document.getFeature()) {
            if (feature instanceof Placemark) {
                GeoFeature geoFeature = convertPlacemarkToGeoFeature((Placemark) feature, geoFile);
                if (geoFeature != null) features.add(geoFeature);
            } else if (feature instanceof Folder) {
                extractFeaturesFromFolder((Folder) feature, features, geoFile);
            }
        }
    }

    private void extractFeaturesFromFolder(Folder folder, List<GeoFeature> features, GeoFile geoFile) {
        for (Feature feature : folder.getFeature()) {
            if (feature instanceof Placemark) {
                GeoFeature geoFeature = convertPlacemarkToGeoFeature((Placemark) feature, geoFile);
                if (geoFeature != null) features.add(geoFeature);
            } else if (feature instanceof Folder) {
                extractFeaturesFromFolder((Folder) feature, features, geoFile);
            }
        }
    }

    private GeoFeature convertSimpleFeatureToGeoFeature(SimpleFeature simpleFeature, GeoFile geoFile) {
        try {
            GeoFeature geoFeature = new GeoFeature();
            geoFeature.setGeoFile(geoFile);

            Geometry geometry = (Geometry) simpleFeature.getDefaultGeometry();
            if (geometry == null) return null;

            geoFeature.setGeometry(geometry);
            geoFeature.setFeatureType(geometry.getGeometryType());

            if (simpleFeature.getAttribute("name") != null) {
                geoFeature.setName(simpleFeature.getAttribute("name").toString());
            }
            if (simpleFeature.getAttribute("description") != null) {
                geoFeature.setDescription(simpleFeature.getAttribute("description").toString());
            }

            Map<String, Object> properties = new HashMap<>();
            simpleFeature.getProperties().forEach(prop -> {
                String propName = prop.getName().toString();
                Object propValue = prop.getValue();

                // Skip geometry and null values
                if (!(propValue instanceof Geometry) && propValue != null) {
                    properties.put(propName, propValue);
                }
            });

            // Only set properties if we have any
            if (!properties.isEmpty()) {
                geoFeature.setProperties(objectMapper.writeValueAsString(properties));
            } else {
                geoFeature.setProperties("{}");
            }

            return geoFeature;
        } catch (Exception e) {
            log.error("Error converting feature: {}", e.getMessage(), e);
            return null;
        }
    }

    private GeoFeature convertPlacemarkToGeoFeature(Placemark placemark, GeoFile geoFile) {
        try {
            GeoFeature geoFeature = new GeoFeature();
            geoFeature.setGeoFile(geoFile);
            geoFeature.setName(placemark.getName());
            geoFeature.setDescription(placemark.getDescription());

            if (placemark.getGeometry() != null) {
                Geometry geometry = convertKmlGeometryToJTS(placemark.getGeometry());
                if (geometry == null) return null;

                geoFeature.setGeometry(geometry);
                geoFeature.setFeatureType(geometry.getGeometryType());
            }

            Map<String, Object> properties = new HashMap<>();
            properties.put("styleUrl", placemark.getStyleUrl());
            geoFeature.setProperties(objectMapper.writeValueAsString(properties));

            return geoFeature;
        } catch (Exception e) {
            log.error("Error converting placemark: {}", e.getMessage());
            return null;
        }
    }

    private Geometry convertKmlGeometryToJTS(de.micromata.opengis.kml.v_2_2_0.Geometry kmlGeometry) {
        if (kmlGeometry instanceof de.micromata.opengis.kml.v_2_2_0.Point) {
            de.micromata.opengis.kml.v_2_2_0.Point kmlPoint =
                    (de.micromata.opengis.kml.v_2_2_0.Point) kmlGeometry;
            List<de.micromata.opengis.kml.v_2_2_0.Coordinate> coords = kmlPoint.getCoordinates();
            if (!coords.isEmpty()) {
                de.micromata.opengis.kml.v_2_2_0.Coordinate coord = coords.get(0);
                return geometryFactory.createPoint(
                        new Coordinate(coord.getLongitude(), coord.getLatitude())
                );
            }
        } else if (kmlGeometry instanceof LineString) {
            LineString kmlLine = (LineString) kmlGeometry;
            Coordinate[] coords = kmlLine.getCoordinates().stream()
                    .map(c -> new Coordinate(c.getLongitude(), c.getLatitude()))
                    .toArray(Coordinate[]::new);
            return geometryFactory.createLineString(coords);
        } else if (kmlGeometry instanceof Polygon) {
            Polygon kmlPolygon = (Polygon) kmlGeometry;
            if (kmlPolygon.getOuterBoundaryIs() != null &&
                    kmlPolygon.getOuterBoundaryIs().getLinearRing() != null) {
                List<de.micromata.opengis.kml.v_2_2_0.Coordinate> ringCoords =
                        kmlPolygon.getOuterBoundaryIs().getLinearRing().getCoordinates();
                Coordinate[] coords = ringCoords.stream()
                        .map(c -> new Coordinate(c.getLongitude(), c.getLatitude()))
                        .toArray(Coordinate[]::new);
                return geometryFactory.createPolygon(coords);
            }
        }
        return null;
    }

    private Geometry calculateBoundingBox(List<GeoFeature> features) {
        if (features.isEmpty()) return null;

        Geometry union = features.get(0).getGeometry();
        for (int i = 1; i < features.size(); i++) {
            union = union.union(features.get(i).getGeometry());
        }

        return union.getEnvelope();
    }

    private void unzipShapefile(InputStream zipStream, Path targetDir) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(zipStream)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    Path filePath = targetDir.resolve(entry.getName());
                    Files.createDirectories(filePath.getParent());
                    Files.copy(zis, filePath);
                }
                zis.closeEntry();
            }
        }
    }

    private File findShapefileInDirectory(Path directory) throws IOException {
        try (Stream<Path> paths = Files.walk(directory)) {
            return paths
                    .filter(p -> p.toString().endsWith(".shp"))
                    .map(Path::toFile)
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("No .shp file found in archive"));
        }
    }

    private void deleteDirectory(Path directory) {
        try {
            if (Files.exists(directory)) {
                Files.walk(directory)
                        .sorted(Comparator.reverseOrder())
                        .forEach(path -> {
                            try {
                                Files.delete(path);
                            } catch (IOException e) {
                                log.warn("Failed to delete temp file: {}", path);
                            }
                        });
            }
        } catch (IOException e) {
            log.warn("Failed to clean up temp directory: {}", directory);
        }
    }


//    public List<GeoFile> findFilesInBounds(double minX, double minY, double maxX, double maxY) {
//        return geoFileRepository.findFilesIntersectingBounds(minX, minY, maxX, maxY);
//    }
//
//    public List<GeoFile> findFilesNearPoint(double longitude, double latitude, double meters) {
//        return geoFileRepository.findFilesNearPoint(longitude, latitude, meters);
//    }
//
//    public List<GeoFeature> findFeaturesInBounds(double minX, double minY, double maxX, double maxY) {
//        return geoFeatureRepository.findFeaturesIntersectingBounds(minX, minY, maxX, maxY);
//    }
//
//    public List<GeoFeature> findFeaturesNearPoint(double longitude, double latitude, double meters) {
//        return geoFeatureRepository.findFeaturesNearPoint(longitude, latitude, meters);
//    }
//
//    public List<GeoFeature> findFeaturesContainingPoint(double longitude, double latitude) {
//        return geoFeatureRepository.findFeaturesContainingPoint(longitude, latitude);
//    }
//

    private GeoFileDTO mapToDto(GeoFile file) {
        return new GeoFileDTO(
                file.getId(),
                file.getFarm().getId(),
                file.getName(),
                file.getDescription(),
                file.getFileType(),
                file.getOriginalFileName(),
                file.getFeatureCount(),
                file.getCreatedAt(),
                file.getUpdatedAt()
        );
    }
}