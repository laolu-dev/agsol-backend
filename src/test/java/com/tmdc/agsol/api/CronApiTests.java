package com.tmdc.agsol.api;

import com.tmdc.agsol.services.CloudStorageService.StoredObject;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CronApiTests extends ApiTestSupport {
    @Autowired
    private JdbcTemplate jdbc;

    private void insertCode(String email, String expiresIn) {
        jdbc.update("INSERT INTO otp_code (id, email, otp_code, created_at, expires_at, verified, attempts) "
                + "VALUES (gen_random_uuid(), ?, '123456', now(), now() + ?::interval, false, 0)", email, expiresIn);
    }

    @Test
    void cleanupNeedsTheCronSecret() throws Exception {
        mvc.perform(get("/internal/cron/cleanup")).andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/cron/cleanup").header("Authorization", "Bearer wrong"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/cron/cleanup").header("Authorization", "test-cron-secret"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cleanupDeletesOnlyExpiredCodesAndTokens() throws Exception {
        insertCode("old@example.com", "-1 hour");
        insertCode("new@example.com", "5 minutes");
        Session ada = registerAndLogin("ada@example.com");
        jdbc.update("INSERT INTO verification_tokens (id, token, farmer_id, used, created_at, expired_at) "
                + "VALUES (gen_random_uuid(), 'expired-token', ?, false, now() - interval '2 days', now() - interval '1 day')", ada.id());

        mvc.perform(get("/internal/cron/cleanup").header("Authorization", "Bearer test-cron-secret"))
                .andExpect(status().isNoContent());

        assertThat(jdbc.queryForList("SELECT email FROM otp_code", String.class)).containsExactly("new@example.com");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM verification_tokens WHERE token = 'expired-token'", Integer.class))
                .isZero();
    }

    @Test
    void cleanupDeletesOnlyOldUploadsThatWereNeverRecorded() throws Exception {
        Session ada = registerAndLogin("ada@example.com");
        UUID farm = createFarm(ada, "North field");
        mvc.perform(multipart("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries", farm, ada.id())
                        .file(new MockMultipartFile("file", "field.geojson", "application/geo+json",
                                "{\"type\":\"FeatureCollection\",\"features\":[]}".getBytes()))
                        .header("Authorization", ada.bearer()))
                .andExpect(status().isCreated());
        String recorded = jdbc.queryForObject("SELECT file_path FROM farm_boundary_file", String.class);
        String folder = "farm-boundaries/" + farm;

        Instant twoDaysAgo = Instant.now().minus(Duration.ofDays(2));
        when(storageService.list("farm-boundaries")).thenReturn(List.of(
                new StoredObject(farm.toString(), null),
                new StoredObject("stray-file-at-the-root.geojson", twoDaysAgo)));
        when(storageService.list(folder)).thenReturn(List.of(
                new StoredObject(recorded.substring(folder.length() + 1), twoDaysAgo),
                new StoredObject("never-confirmed_field.kml", twoDaysAgo),
                new StoredObject("still-uploading_field.kml", Instant.now().minus(Duration.ofHours(1))),
                new StoredObject(".emptyFolderPlaceholder", twoDaysAgo),
                new StoredObject("subfolder", null)));

        mvc.perform(get("/internal/cron/cleanup").header("Authorization", "Bearer test-cron-secret"))
                .andExpect(status().isNoContent());

        verify(storageService).deleteAll(List.of(folder + "/never-confirmed_field.kml"));
    }

    @Test
    void cleanupWithNothingAbandonedDeletesNothing() throws Exception {
        mvc.perform(get("/internal/cron/cleanup").header("Authorization", "Bearer test-cron-secret"))
                .andExpect(status().isNoContent());

        verify(storageService, never()).deleteAll(anyList());
    }
}
