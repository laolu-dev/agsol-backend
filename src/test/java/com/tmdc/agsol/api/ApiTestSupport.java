package com.tmdc.agsol.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tmdc.agsol.config.ErrorReporter;
import com.tmdc.agsol.services.CloudStorageService;
import com.tmdc.agsol.services.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the real application against the test database. Email and file storage are mocked,
 * so tests can read the codes and links that would have been emailed.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class ApiTestSupport {
    protected record Session(UUID id, String token) {
        String bearer() {
            return "Bearer " + token;
        }
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    protected EmailService emailService;

    @MockitoBean
    protected CloudStorageService storageService;

    @MockitoBean
    protected ErrorReporter errorReporter;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("TRUNCATE farm_boundary_file, farm, verification_tokens, otp_code, farmer CASCADE");
    }

    /** Makes the mocked storage serve this content for ranged reads of the path. */
    protected void storeFile(String path, byte[] content) {
        when(storageService.readRange(eq(path), anyLong(), anyInt())).thenAnswer(call -> {
            long from = call.getArgument(1);
            int length = call.getArgument(2);
            int start = (int) Math.min(from, content.length);
            int end = (int) Math.min(from + length, content.length);
            return new CloudStorageService.FilePart(Arrays.copyOfRange(content, start, end), content.length);
        });
    }

    protected JdbcTemplate jdbc() {
        return jdbc;
    }

    protected String body(Object value) throws Exception {
        return json.writeValueAsString(value);
    }

    protected JsonNode read(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    /** Signs up and confirms the email through the API. */
    protected void signUpAndConfirm(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/sign-up")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", "Ada", "lastName", "Farmer", "email", email))))
                .andExpect(status().isCreated());

        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendVerificationEmail(eq(email), anyString(), link.capture());
        String token = link.getValue().substring(link.getValue().indexOf("token=") + "token=".length());

        mvc.perform(get("/api/v1/auth/confirm-email").param("token", token))
                .andExpect(status().isFound());
    }

    /** Requests a login code and returns the one that was emailed. */
    protected String requestCode(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/login/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", email))))
                .andExpect(status().isOk());

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendOtp(eq(email), anyString(), code.capture());
        return code.getValue();
    }

    protected MvcResult submitCode(String email, String code) throws Exception {
        return mvc.perform(post("/api/v1/auth/login/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", email, "otpCode", code))))
                .andReturn();
    }

    protected Session registerAndLogin(String email) throws Exception {
        signUpAndConfirm(email);
        MvcResult login = submitCode(email, requestCode(email));

        UUID id = UUID.fromString(read(login).path("data").path("id").asText());
        String token = login.getResponse().getCookie("ACCESS_TOKEN").getValue();
        return new Session(id, token);
    }

    protected UUID createFarm(Session session, String name) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/farms")
                        .header("Authorization", session.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("farmName", name, "farmLocation", "Ibadan"))))
                .andExpect(status().isCreated())
                .andReturn();

        return UUID.fromString(read(result).path("data").path("id").asText());
    }
}
