package com.tmdc.agsol.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthApiTests extends ApiTestSupport {

    @Test
    void loginCodeIsSixRandomDigitsAndWorksOnce() throws Exception {
        signUpAndConfirm("ada@example.com");
        String code = requestCode("ada@example.com");

        assertThat(code).matches("\\d{6}");
        assertThat(submitCode("ada@example.com", code).getResponse().getStatus()).isEqualTo(200);
        assertThat(submitCode("ada@example.com", code).getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void codeIsDestroyedAfterFiveWrongGuesses() throws Exception {
        signUpAndConfirm("ada@example.com");
        String code = requestCode("ada@example.com");
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 4; i++) {
            mvc.perform(post("/api/v1/auth/login/otp/verify")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body(Map.of("email", "ada@example.com", "otpCode", wrong))))
                    .andExpect(status().isBadRequest());
        }
        MvcResult fifth = submitCode("ada@example.com", wrong);
        assertThat(read(fifth).path("message").asText()).contains("Too many");

        // Even the right code is useless now
        assertThat(submitCode("ada@example.com", code).getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void unknownEmailGetsTheSameAnswerAndNoEmail() throws Exception {
        signUpAndConfirm("ada@example.com");

        String known = mvc.perform(post("/api/v1/auth/login/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "ada@example.com"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String unknown = mvc.perform(post("/api/v1/auth/login/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "nobody@example.com"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(unknown).isEqualTo(known);
        verify(emailService, never()).sendOtp(org.mockito.ArgumentMatchers.eq("nobody@example.com"), anyString(), anyString());
        assertThat(submitCode("nobody@example.com", "123456").getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void secondCodeRequestWithinTheCooldownSendsNothing() throws Exception {
        signUpAndConfirm("ada@example.com");
        requestCode("ada@example.com");
        requestCode("ada@example.com");

        verify(emailService, times(1)).sendOtp(org.mockito.ArgumentMatchers.eq("ada@example.com"), anyString(), anyString());
    }

    @Test
    void unverifiedAccountGetsNoLoginCode() throws Exception {
        mvc.perform(post("/api/v1/auth/sign-up")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", "Ada", "lastName", "Farmer", "email", "ada@example.com"))))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/v1/auth/login/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "ada@example.com"))))
                .andExpect(status().isOk());

        verify(emailService, never()).sendOtp(anyString(), anyString(), anyString());
    }

    @Test
    void missingTokenIsA401() throws Exception {
        mvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void logoutRevokesTheToken() throws Exception {
        Session ada = registerAndLogin("ada@example.com");
        mvc.perform(get("/api/v1/auth/me").header("Authorization", ada.bearer()))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/auth/logout").header("Authorization", ada.bearer()))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/auth/me").header("Authorization", ada.bearer()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidSignUpIsA400WithTheReason() throws Exception {
        mvc.perform(post("/api/v1/auth/sign-up")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", "", "lastName", "Farmer", "email", "not-an-email"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("First name is required")));
    }

    @Test
    void badConfirmationLinkRedirectsWithFailure() throws Exception {
        mvc.perform(get("/api/v1/auth/confirm-email").param("token", "no-such-token"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("status=false")));
    }

    @Test
    void accountCanBeDeleted() throws Exception {
        Session ada = registerAndLogin("ada@example.com");
        createFarm(ada, "North field");

        mvc.perform(delete("/api/v1/auth/profile/{id}", ada.id()).header("Authorization", ada.bearer()))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/auth/me").header("Authorization", ada.bearer()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void emailsAreCaseAndWhitespaceInsensitive() throws Exception {
        mvc.perform(post("/api/v1/auth/sign-up")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", "Ada", "lastName", "Farmer", "email", " Ada@Example.COM "))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email").value("ada@example.com"));

        // The same address in another case is the same account
        mvc.perform(post("/api/v1/auth/sign-up")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", "Ada", "lastName", "Again", "email", "ADA@example.com"))))
                .andExpect(status().isConflict());

        // Confirm via the emailed link, then log in using yet another spelling
        org.mockito.ArgumentCaptor<String> link = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerificationEmail(org.mockito.ArgumentMatchers.eq("ada@example.com"), anyString(), link.capture());
        mvc.perform(get("/api/v1/auth/confirm-email")
                        .param("token", link.getValue().substring(link.getValue().indexOf("token=") + 6)))
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("status=true")));

        String code = requestCode("ada@example.com");
        assertThat(submitCode(" Ada@EXAMPLE.com", code).getResponse().getStatus()).isEqualTo(200);
    }
}
