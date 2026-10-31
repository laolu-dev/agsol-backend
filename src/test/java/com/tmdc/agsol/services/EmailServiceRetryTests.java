package com.tmdc.agsol.services;

import com.sendgrid.Request;
import com.sendgrid.Response;
import com.sendgrid.SendGrid;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.IContext;

import java.io.IOException;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailServiceRetryTests {
    private final SendGrid sendGrid = mock(SendGrid.class);
    private EmailService emailService;

    @BeforeEach
    void setUp() {
        TemplateEngine templates = mock(TemplateEngine.class);
        when(templates.process(anyString(), any(IContext.class))).thenReturn("<p>code</p>");

        emailService = new EmailService(templates);
        ReflectionTestUtils.setField(emailService, "sendGrid", sendGrid);
        ReflectionTestUtils.setField(emailService, "fromEmail", "no-reply@example.com");
        ReflectionTestUtils.setField(emailService, "replyToEmail", "support@example.com");
    }

    private static Response status(int code) {
        return new Response(code, "", Map.of());
    }

    @Test
    void retriesRateLimitsAndServerErrorsUntilItSucceeds() throws IOException {
        when(sendGrid.api(any(Request.class))).thenReturn(status(429), status(503), status(202));

        emailService.sendOtp("ada@example.com", "Ada", "482193");

        verify(sendGrid, times(3)).api(any(Request.class));
    }

    @Test
    void givesUpAfterThreeAttempts() throws IOException {
        when(sendGrid.api(any(Request.class))).thenReturn(status(503));

        emailService.sendOtp("ada@example.com", "Ada", "482193");

        verify(sendGrid, times(3)).api(any(Request.class));
    }

    @Test
    void doesNotRetryClientErrors() throws IOException {
        when(sendGrid.api(any(Request.class))).thenReturn(status(400));

        emailService.sendOtp("ada@example.com", "Ada", "482193");

        verify(sendGrid, times(1)).api(any(Request.class));
    }
}
