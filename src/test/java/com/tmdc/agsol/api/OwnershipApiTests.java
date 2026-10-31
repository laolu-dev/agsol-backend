package com.tmdc.agsol.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** One farmer must never be able to read or change another farmer's data. */
class OwnershipApiTests extends ApiTestSupport {
    private Session ada;
    private Session bola;
    private UUID adaFarm;

    @BeforeEach
    void twoFarmers() throws Exception {
        ada = registerAndLogin("ada@example.com");
        bola = registerAndLogin("bola@example.com");
        adaFarm = createFarm(ada, "North field");
    }

    @Test
    void ownerCanReadTheirOwnData() throws Exception {
        mvc.perform(get("/api/v1/farms/{id}", adaFarm).header("Authorization", ada.bearer()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/farms/farmer/{id}", ada.id()).header("Authorization", ada.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get("/api/v1/farms/search/farmer/{id}", ada.id()).param("query", "north")
                        .header("Authorization", ada.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get("/api/v1/auth/profile/{id}", ada.id()).header("Authorization", ada.bearer()))
                .andExpect(status().isOk());
    }

    @Test
    void anotherFarmersProfileIsForbidden() throws Exception {
        mvc.perform(get("/api/v1/auth/profile/{id}", ada.id()).header("Authorization", bola.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/auth/profile/{id}", ada.id()).header("Authorization", bola.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", "X", "lastName", "Y"))))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/auth/profile/{id}", ada.id()).header("Authorization", bola.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/auth/profile/{id}", ada.id()).header("Authorization", bola.bearer()))
                .andExpect(status().isForbidden());

        // Ada is untouched
        mvc.perform(get("/api/v1/auth/me").header("Authorization", ada.bearer()))
                .andExpect(status().isOk());
    }

    @Test
    void anotherFarmersFarmsAreForbidden() throws Exception {
        mvc.perform(get("/api/v1/farms/{id}", adaFarm).header("Authorization", bola.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/farms/farmer/{id}", ada.id()).header("Authorization", bola.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/farms/search/farmer/{id}", ada.id()).param("query", "north")
                        .header("Authorization", bola.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/farms/{id}", adaFarm).header("Authorization", bola.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("farmName", "Taken", "farmLocation", "Elsewhere"))))
                .andExpect(status().isForbidden());
        // Even with Bola's own ID in the URL, the farm isn't Bola's
        mvc.perform(delete("/api/v1/farms/{id}/farmer/{farmerId}", adaFarm, bola.id())
                        .header("Authorization", bola.bearer()))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/farms/{id}", adaFarm).header("Authorization", ada.bearer()))
                .andExpect(jsonPath("$.data.farmName").value("North field"));
    }

    @Test
    void anotherFarmersBoundaryFilesAreForbidden() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "field.geojson",
                "application/octet-stream", "{\"type\":\"FeatureCollection\",\"features\":[]}"
                .getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries", adaFarm, bola.id())
                        .file(file).header("Authorization", bola.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(multipart("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries", adaFarm, ada.id())
                        .file(file).header("Authorization", bola.bearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingFarmIsStillNotFound() throws Exception {
        mvc.perform(get("/api/v1/farms/{id}", UUID.randomUUID()).header("Authorization", bola.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void farmerIdInTheBodyIsIgnored() throws Exception {
        mvc.perform(post("/api/v1/farms").header("Authorization", bola.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("farmerId", ada.id(), "farmName", "Planted", "farmLocation", "Oyo"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.farmerId").value(bola.id().toString()));
    }
}
