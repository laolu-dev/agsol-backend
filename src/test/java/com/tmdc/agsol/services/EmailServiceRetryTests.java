package com.tmdc.agsol.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.IContext;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** The API tests mock EmailService, so its real calls to Resend are checked here. */
@RestClientTest(value = EmailService.class, properties = {
        "resend.api.key=re_test",
        "resend.api.url=https://api.resend.test",
        "app.email.from=AgSoln <no-reply@example.com>",
        "app.email.reply-to=support@example.com"
})
class EmailServiceRetryTests {
    private static final String SEND = "https://api.resend.test/emails";

    @Autowired
    private EmailService emailService;

    @Autowired
    private MockRestServiceServer server;

    @MockitoBean
    private TemplateEngine templates;

    @BeforeEach
    void setUp() {
        when(templates.process(anyString(), any(IContext.class))).thenReturn("<p>code</p>");
    }

    @Test
    void sendsTheEmailWithTheApiKey() {
        server.expect(requestTo(SEND))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer re_test"))
                .andExpect(jsonPath("$.from").value("AgSoln <no-reply@example.com>"))
                .andExpect(jsonPath("$.to[0]").value("ada@example.com"))
                .andExpect(jsonPath("$.reply_to").value("support@example.com"))
                .andExpect(jsonPath("$.subject").value("AgSoln - Login OTP Code"))
                .andExpect(jsonPath("$.html").value("<p>code</p>"))
                .andRespond(withSuccess("{\"id\":\"e1\"}", MediaType.APPLICATION_JSON));

        emailService.sendOtp("ada@example.com", "Ada", "482193");

        server.verify();
    }

    @Test
    void retriesRateLimitsAndServerErrorsWithTheSameIdempotencyKey() {
        Set<String> keys = new HashSet<>();
        server.expect(requestTo(SEND))
                .andExpect(request -> keys.add(request.getHeaders().getFirst("Idempotency-Key")))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(SEND))
                .andExpect(request -> keys.add(request.getHeaders().getFirst("Idempotency-Key")))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(SEND))
                .andExpect(request -> keys.add(request.getHeaders().getFirst("Idempotency-Key")))
                .andRespond(withSuccess("{\"id\":\"e1\"}", MediaType.APPLICATION_JSON));

        emailService.sendVerificationEmail("ada@example.com", "Ada", "https://example.com/confirm");

        server.verify();
        assertThat(keys).hasSize(1).doesNotContainNull();
    }

    @Test
    void givesUpAfterThreeAttempts() {
        server.expect(ExpectedCount.times(3), requestTo(SEND))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        emailService.sendOtp("ada@example.com", "Ada", "482193");

        server.verify();
    }

    @Test
    void doesNotRetryClientErrors() {
        server.expect(ExpectedCount.once(), requestTo(SEND))
                .andRespond(withStatus(HttpStatus.FORBIDDEN)
                        .body("{\"name\":\"validation_error\",\"message\":\"The domain is not verified\"}")
                        .contentType(MediaType.APPLICATION_JSON));

        emailService.sendOtp("ada@example.com", "Ada", "482193");

        server.verify();
    }
}
