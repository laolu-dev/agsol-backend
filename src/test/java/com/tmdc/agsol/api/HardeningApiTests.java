package com.tmdc.agsol.api;

import com.tmdc.agsol.models.Farm;
import com.tmdc.agsol.repositories.FarmRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Correctness and security fixes from the production review (Phase 6). */
class HardeningApiTests extends ApiTestSupport {
    // Same key as jwt.secretKey in application-test.properties
    private static final byte[] TEST_JWT_KEY = Base64.getDecoder().decode("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private FarmRepository farmRepository;

    @Autowired
    private TransactionTemplate transaction;

    @Test
    void loginCodesAreStoredHashed() throws Exception {
        signUpAndConfirm("ada@example.com");
        String code = requestCode("ada@example.com");

        Map<String, Object> row = jdbc.queryForMap("SELECT otp_code, code_hash FROM otp_code");
        assertThat(row.get("otp_code")).isNull();
        assertThat((String) row.get("code_hash")).hasSize(64).doesNotContain(code);

        assertThat(submitCode("ada@example.com", code).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void plaintextCodesIssuedBeforeTheUpgradeStillWork() throws Exception {
        signUpAndConfirm("ada@example.com");
        jdbc.update("INSERT INTO otp_code (id, email, otp_code, attempts, created_at, expires_at, verified) "
                + "VALUES (?, 'ada@example.com', '123456', 0, now() AT TIME ZONE 'UTC', "
                + "(now() + interval '5 minutes') AT TIME ZONE 'UTC', false)", UUID.randomUUID());

        assertThat(submitCode("ada@example.com", "654321").getResponse().getStatus()).isEqualTo(400);
        assertThat(submitCode("ada@example.com", "123456").getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void openingTheConfirmationLinkTwiceStillLandsOnSuccess() throws Exception {
        mvc.perform(post("/api/v1/auth/sign-up")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", "Ada", "lastName", "Farmer", "email", "ada@example.com"))))
                .andExpect(status().isCreated());
        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendVerificationEmail(eq("ada@example.com"), anyString(), link.capture());
        String token = link.getValue().substring(link.getValue().indexOf("token=") + "token=".length());

        // A mail scanner opens the link first, then the user clicks it
        for (int i = 0; i < 2; i++) {
            mvc.perform(get("/api/v1/auth/confirm-email").param("token", token))
                    .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("status=true")));
        }
    }

    @Test
    void profileUpdateSavesTheImage() throws Exception {
        Session ada = registerAndLogin("ada@example.com");

        updateProfile(ada, Map.of("firstName", "Ada", "lastName", "Farmer", "imageUrl", "https://img.example/ada.png"))
                .andExpect(jsonPath("$.data.imageUrl").value("https://img.example/ada.png"));
        // Left out: unchanged
        updateProfile(ada, Map.of("firstName", "Ada", "lastName", "Lovelace"))
                .andExpect(jsonPath("$.data.lastName").value("Lovelace"))
                .andExpect(jsonPath("$.data.imageUrl").value("https://img.example/ada.png"));
        // Blank: removed
        updateProfile(ada, Map.of("firstName", "Ada", "lastName", "Lovelace", "imageUrl", " "))
                .andExpect(jsonPath("$.data.imageUrl").doesNotExist());
    }

    private org.springframework.test.web.servlet.ResultActions updateProfile(Session session, Map<String, String> fields)
            throws Exception {
        return mvc.perform(put("/api/v1/auth/profile/{id}", session.id())
                        .header("Authorization", session.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(fields)))
                .andExpect(status().isOk());
    }

    @Test
    void updatingAFarmSetsUpdatedAt() throws Exception {
        Session ada = registerAndLogin("ada@example.com");
        UUID farm = createFarm(ada, "North field");

        mvc.perform(patch("/api/v1/farms/{id}", farm)
                        .header("Authorization", ada.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("farmName", "South field", "farmLocation", "Ibadan"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedAt").isNotEmpty());
    }

    @Test
    void signedTokenWithoutAUserIdIsA401() throws Exception {
        Instant now = Instant.now();
        String token = Jwts.builder()
                .issuer("agsol-backend")
                .audience().add("agsol-app").and()
                .subject("ada@example.com")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(TEST_JWT_KEY), Jwts.SIG.HS256)
                .compact();

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void loginCookieLivesAsLongAsTheToken() throws Exception {
        signUpAndConfirm("ada@example.com");
        MvcResult login = submitCode("ada@example.com", requestCode("ada@example.com"));

        // JWT_EXPIRATION_HOURS defaults to 1
        assertThat(login.getResponse().getCookie("ACCESS_TOKEN").getMaxAge()).isEqualTo(3600);
    }

    @Test
    void cookieRequestsFromOtherSitesAreRefused() throws Exception {
        Session ada = registerAndLogin("ada@example.com");
        Cookie cookie = new Cookie("ACCESS_TOKEN", ada.token());

        // A page on another site posting to the API with the user's cookie
        mvc.perform(post("/api/v1/auth/logout").cookie(cookie).header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/auth/me").cookie(cookie))
                .andExpect(status().isOk());

        // The frontend's own origin is allowed
        mvc.perform(post("/api/v1/auth/logout").cookie(cookie).header("Origin", "http://localhost:9000"))
                .andExpect(status().isNoContent());
    }

    @Test
    void concurrentEditsToOneFarmConflict() throws Exception {
        Session ada = registerAndLogin("ada@example.com");
        UUID farmId = createFarm(ada, "North field");

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            Farm farm = farmRepository.findById(farmId).orElseThrow();
            // Another request saves the farm in between
            jdbc.update("UPDATE farm SET version = version + 1 WHERE id = ?", farmId);
            farm.setFarmName("Renamed");
            farmRepository.saveAndFlush(farm);
        })).isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    void loginCodeLengthMustFitTheSchema() {
        var service = new com.tmdc.agsol.services.OtpService(null, null);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "codeLength", 8);

        assertThatThrownBy(() -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "init"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OTP_LENGTH");
    }
}
