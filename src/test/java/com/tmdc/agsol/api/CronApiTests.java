package com.tmdc.agsol.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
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
}
