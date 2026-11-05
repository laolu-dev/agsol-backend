package com.tmdc.agsol.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AccountApiTests extends ApiTestSupport {

    private void resendVerification(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/resend-verification-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", email))))
                .andExpect(status().isOk());
    }

    @Test
    void verificationEmailIsResentOnlyToUnverifiedAccountsAndNotTooOften() throws Exception {
        mvc.perform(post("/api/v1/auth/sign-up")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", "Ada", "lastName", "Farmer", "email", "ada@example.com"))))
                .andExpect(status().isCreated());

        // Within a minute of sign-up: same answer, no second email
        resendVerification("ada@example.com");
        verify(emailService, times(1)).sendVerificationEmail(eq("ada@example.com"), anyString(), anyString());

        // Unknown addresses get the same answer and nothing is sent
        resendVerification("nobody@example.com");
        verify(emailService, never()).sendVerificationEmail(eq("nobody@example.com"), anyString(), anyString());
    }

    @Test
    void verifiedAccountsGetNoVerificationEmail() throws Exception {
        signUpAndConfirm("ada@example.com");
        resendVerification("ada@example.com");

        verify(emailService, times(1)).sendVerificationEmail(eq("ada@example.com"), anyString(), anyString());
    }

    @Test
    void profileCanBeUpdated() throws Exception {
        Session ada = registerAndLogin("ada@example.com");

        mvc.perform(put("/api/v1/auth/profile/{id}", ada.id()).header("Authorization", ada.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", "Adaeze", "lastName", "Okafor"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstName").value("Adaeze"));

        mvc.perform(get("/api/v1/auth/profile/{id}", ada.id()).header("Authorization", ada.bearer()))
                .andExpect(jsonPath("$.data.lastName").value("Okafor"));
    }

    @Test
    void deactivatedAccountsAreSignedOutAndCannotLogIn() throws Exception {
        Session ada = registerAndLogin("ada@example.com");

        mvc.perform(patch("/api/v1/auth/profile/{id}", ada.id()).header("Authorization", ada.bearer()))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/auth/me").header("Authorization", ada.bearer()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "ada@example.com"))))
                .andExpect(status().isOk());
        verify(emailService, times(1)).sendOtp(eq("ada@example.com"), anyString(), anyString());
    }

    @Test
    void malformedRequestsGetClearClientErrors() throws Exception {
        Session ada = registerAndLogin("ada@example.com");

        mvc.perform(post("/api/v1/farms").header("Authorization", ada.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed request body"));
        mvc.perform(post("/api/v1/farms").header("Authorization", ada.bearer())
                        .contentType(MediaType.TEXT_PLAIN).content("farm"))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(get("/api/v1/farms/not-a-uuid").header("Authorization", ada.bearer()))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/farms").header("Authorization", ada.bearer()))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(get("/api/v1/farms/search/farmer/{id}", ada.id()).header("Authorization", ada.bearer()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/nothing-here").header("Authorization", ada.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingAnAccountRemovesItsFarmsFilesAndStoredFiles() throws Exception {
        Session ada = registerAndLogin("ada@example.com");
        java.util.UUID farm = createFarm(ada, "North field");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries", farm, ada.id())
                        .file(new org.springframework.mock.web.MockMultipartFile("file", "f.geojson", "application/json",
                                "{\"type\":\"FeatureCollection\",\"features\":[]}".getBytes()))
                        .header("Authorization", ada.bearer()))
                .andExpect(status().isCreated());
        createFarm(ada, "South field");
        String storedPath = jdbc().queryForObject("SELECT file_path FROM farm_boundary_file", String.class);

        mvc.perform(delete("/api/v1/auth/profile/{id}", ada.id()).header("Authorization", ada.bearer()))
                .andExpect(status().isOk());

        for (String table : java.util.List.of("farmer", "farm", "farm_boundary_file", "verification_tokens", "otp_code")) {
            org.assertj.core.api.Assertions.assertThat(
                    jdbc().queryForObject("SELECT count(*) FROM " + table, Integer.class)).as(table).isZero();
        }
        verify(storageService).deleteAll(java.util.List.of(storedPath));
    }
}
