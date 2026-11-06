package com.tmdc.agsol.api;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FarmQueryApiTests extends ApiTestSupport {
    private static final byte[] GEOJSON = "{\"type\":\"FeatureCollection\",\"features\":[]}"
            .getBytes(StandardCharsets.UTF_8);

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Session ada;

    @BeforeEach
    void farmer() throws Exception {
        ada = registerAndLogin("ada@example.com");
    }

    private void addFarmsWithFiles(int count) throws Exception {
        for (int i = 0; i < count; i++) {
            UUID farm = createFarm(ada, "Field " + UUID.randomUUID());
            mvc.perform(multipart("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries", farm, ada.id())
                            .file(new MockMultipartFile("file", "f.geojson", "application/json", GEOJSON))
                            .header("Authorization", ada.bearer()))
                    .andExpect(status().isCreated());
        }
    }

    private long statementsFor(String url) throws Exception {
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        mvc.perform(get(url).header("Authorization", ada.bearer())).andExpect(status().isOk());
        return stats.getPrepareStatementCount();
    }

    @Test
    void listingFarmsDoesNotRunAQueryPerFarm() throws Exception {
        addFarmsWithFiles(3);
        long withThree = statementsFor("/api/v1/farms/farmer/" + ada.id());
        long profileWithThree = statementsFor("/api/v1/auth/profile/" + ada.id());

        addFarmsWithFiles(6);
        long withNine = statementsFor("/api/v1/farms/farmer/" + ada.id());
        long profileWithNine = statementsFor("/api/v1/auth/profile/" + ada.id());

        assertThat(withNine).isEqualTo(withThree);
        assertThat(profileWithNine).isEqualTo(profileWithThree);
        assertThat(withNine).isLessThanOrEqualTo(4);
    }

    @Test
    void searchTreatsWildcardsLiterally() throws Exception {
        createFarm(ada, "100% organic");
        createFarm(ada, "North_field");
        createFarm(ada, "Northfield east");

        mvc.perform(get("/api/v1/farms/search/farmer/{id}", ada.id()).param("query", "%")
                        .header("Authorization", ada.bearer()))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].farmName").value("100% organic"));
        mvc.perform(get("/api/v1/farms/search/farmer/{id}", ada.id()).param("query", "h_f")
                        .header("Authorization", ada.bearer()))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].farmName").value("North_field"));
        mvc.perform(get("/api/v1/farms/search/farmer/{id}", ada.id()).param("query", "NORTH")
                        .header("Authorization", ada.bearer()))
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    void pagingIsOptional() throws Exception {
        createFarm(ada, "One");
        createFarm(ada, "Two");
        createFarm(ada, "Three");
        String url = "/api/v1/farms/farmer/" + ada.id();

        mvc.perform(get(url).header("Authorization", ada.bearer()))
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].farmName").value("Three"));
        mvc.perform(get(url).param("page", "0").param("size", "2").header("Authorization", ada.bearer()))
                .andExpect(jsonPath("$.data.length()").value(2));
        mvc.perform(get(url).param("page", "1").param("size", "2").header("Authorization", ada.bearer()))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].farmName").value("One"));
        mvc.perform(get(url).param("size", "500").header("Authorization", ada.bearer()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void profileWithoutFarmsSkipsLoadingThem() throws Exception {
        addFarmsWithFiles(3);

        mvc.perform(get("/api/v1/auth/profile/{id}", ada.id()).header("Authorization", ada.bearer()))
                .andExpect(jsonPath("$.data.farms.length()").value(3));
        mvc.perform(get("/api/v1/auth/profile/{id}", ada.id()).param("includeFarms", "false")
                        .header("Authorization", ada.bearer()))
                .andExpect(jsonPath("$.data.email").value("ada@example.com"))
                .andExpect(jsonPath("$.data.farms").doesNotExist());

        long withFarms = statementsFor("/api/v1/auth/profile/" + ada.id());
        long withoutFarms = statementsFor("/api/v1/auth/profile/" + ada.id() + "?includeFarms=false");
        assertThat(withoutFarms).isLessThan(withFarms);
    }

    @Test
    void authenticatedRequestReadsOnlyTheFarmerAuthColumns() throws Exception {
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", ada.bearer())).andExpect(status().isOk());

        // One query for the auth check, and no Farmer entity loaded for it
        assertThat(stats.getPrepareStatementCount()).isEqualTo(1);
        assertThat(stats.getEntityLoadCount()).isZero();
    }
}
