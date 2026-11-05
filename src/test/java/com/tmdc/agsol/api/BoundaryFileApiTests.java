package com.tmdc.agsol.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import com.tmdc.agsol.exception.NotFoundException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BoundaryFileApiTests extends ApiTestSupport {
    private static final byte[] GEOJSON = "{\"type\":\"FeatureCollection\",\"features\":[]}"
            .getBytes(StandardCharsets.UTF_8);

    private Session ada;
    private UUID farm;

    @BeforeEach
    void farmerWithFarm() throws Exception {
        ada = registerAndLogin("ada@example.com");
        farm = createFarm(ada, "North field");
        when(storageService.getPublicUrl(anyString()))
                .thenAnswer(call -> "https://storage.example/public/" + call.getArgument(0));
    }

    private MvcResult upload(String name, byte[] content) throws Exception {
        return mvc.perform(multipart("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries", farm, ada.id())
                        .file(new MockMultipartFile("file", name, "application/octet-stream", content))
                        .header("Authorization", ada.bearer()))
                .andReturn();
    }

    @Test
    void geojsonUploadStoresTheKeyAndDownloadUsesIt() throws Exception {
        MvcResult uploaded = upload("my field\"; x=.geojson", GEOJSON);
        assertThat(uploaded.getResponse().getStatus()).isEqualTo(201);

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(storageService).upload(any(), key.capture(), eq("application/geo+json"));
        assertThat(key.getValue())
                .startsWith("farm-boundaries/" + farm + "/")
                .doesNotContain("\"", " ", ";");
        // Clients still get the public URL, as before
        assertThat(read(uploaded).path("data").path("filePath").asText())
                .isEqualTo("https://storage.example/public/" + key.getValue());

        String fileId = read(uploaded).path("data").path("id").asText();
        when(storageService.download(key.getValue())).thenReturn(GEOJSON);

        mvc.perform(get("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries/{fileId}/download",
                        farm, ada.id(), fileId).header("Authorization", ada.bearer()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/geo+json"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.startsWith("attachment; filename=")));
    }

    @Test
    void secondBoundaryForTheSameFarmIsRejected() throws Exception {
        assertThat(upload("a.geojson", GEOJSON).getResponse().getStatus()).isEqualTo(201);
        assertThat(upload("b.geojson", GEOJSON).getResponse().getStatus()).isEqualTo(409);
    }

    @Test
    void contentMustMatchTheExtension() throws Exception {
        assertThat(upload("field.geojson", "not json".getBytes()).getResponse().getStatus()).isEqualTo(400);
        assertThat(upload("field.kml", GEOJSON).getResponse().getStatus()).isEqualTo(400);
        assertThat(upload("field.zip", zipWith("readme.txt")).getResponse().getStatus()).isEqualTo(400);
        assertThat(upload("field.shp", new byte[]{1, 2, 3}).getResponse().getStatus()).isEqualTo(400);
        assertThat(upload("field.exe", GEOJSON).getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void zippedShapefileAndKmlAreAccepted() throws Exception {
        assertThat(upload("field.zip", zipWith("field.shp")).getResponse().getStatus()).isEqualTo(201);

        UUID second = createFarm(ada, "South field");
        MvcResult kml = mvc.perform(multipart("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries", second, ada.id())
                        .file(new MockMultipartFile("file", "field.kml", "",
                                "<?xml version=\"1.0\"?><kml xmlns=\"http://www.opengis.net/kml/2.2\"></kml>"
                                        .getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", ada.bearer()))
                .andReturn();
        assertThat(kml.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void deletingTheFileOrFarmRemovesTheStoredFile() throws Exception {
        String fileId = read(upload("a.geojson", GEOJSON)).path("data").path("id").asText();
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(storageService).upload(any(), key.capture(), anyString());

        mvc.perform(delete("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries/{fileId}", farm, ada.id(), fileId)
                        .header("Authorization", ada.bearer()))
                .andExpect(status().isOk());
        verify(storageService).deleteAll(java.util.List.of(key.getValue()));

        upload("b.geojson", GEOJSON);
        ArgumentCaptor<String> secondKey = ArgumentCaptor.forClass(String.class);
        verify(storageService, org.mockito.Mockito.times(2)).upload(any(), secondKey.capture(), anyString());

        mvc.perform(delete("/api/v1/farms/{id}/farmer/{farmerId}", farm, ada.id())
                        .header("Authorization", ada.bearer()))
                .andExpect(status().isOk());
        verify(storageService).deleteAll(java.util.List.of(secondKey.getValue()));
    }

    @Test
    void directUploadIsCheckedThenRecorded() throws Exception {
        when(storageService.createSignedUploadUrl(anyString()))
                .thenAnswer(call -> "https://storage.example/upload/" + call.getArgument(0) + "?token=t");

        MvcResult prepared = mvc.perform(post("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries/upload-url",
                        farm, ada.id())
                        .header("Authorization", ada.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("fileName", "big field.geojson"))))
                .andExpect(status().isOk())
                .andReturn();
        String path = read(prepared).path("data").path("storagePath").asText();
        assertThat(path).startsWith("farm-boundaries/" + farm + "/").endsWith(".geojson");
        assertThat(read(prepared).path("data").path("url").asText()).contains(path);

        // A path for another farm is refused
        mvc.perform(post("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries/confirm", farm, ada.id())
                        .header("Authorization", ada.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("storagePath", "farm-boundaries/" + UUID.randomUUID() + "/x.geojson",
                                "fileName", "x.geojson"))))
                .andExpect(status().isBadRequest());

        // Nothing uploaded yet
        when(storageService.readRange(eq(path), org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyInt()))
                .thenThrow(new NotFoundException("missing"));
        mvc.perform(post("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries/confirm", farm, ada.id())
                        .header("Authorization", ada.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("storagePath", path, "fileName", "big field.geojson"))))
                .andExpect(status().isBadRequest());

        // Uploaded content that isn't GeoJSON is rejected and removed
        org.mockito.Mockito.reset(storageService);
        storeFile(path, "not json".getBytes());
        mvc.perform(post("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries/confirm", farm, ada.id())
                        .header("Authorization", ada.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("storagePath", path, "fileName", "big field.geojson"))))
                .andExpect(status().isBadRequest());
        verify(storageService).delete(path);

        // A valid upload is recorded, and can be downloaded through a signed URL
        storeFile(path, GEOJSON);
        MvcResult confirmed = mvc.perform(post("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries/confirm",
                        farm, ada.id())
                        .header("Authorization", ada.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("storagePath", path, "fileName", "big field.geojson"))))
                .andExpect(status().isCreated())
                .andReturn();
        assertThat(read(confirmed).path("data").path("fileSize").asLong()).isEqualTo(GEOJSON.length);

        when(storageService.createSignedDownloadUrl(eq(path), any())).thenReturn("https://storage.example/signed");
        mvc.perform(get("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries/{fileId}/download-url",
                        farm, ada.id(), read(confirmed).path("data").path("id").asText())
                        .header("Authorization", ada.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.url").value("https://storage.example/signed"));
    }

    private static byte[] zipWith(String entryName) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(entryName));
            zip.write(new byte[]{0, 0, 39, 10});
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }
}
