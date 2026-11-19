package com.tmdc.agsol.services;

import com.tmdc.agsol.config.LogMasking;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Sends email through Resend's HTTP API (https://resend.com/docs/api-reference/emails/send-email). */
@Slf4j
@Service
public class EmailService {
    private static final int MAX_SEND_ATTEMPTS = 3;

    private final TemplateEngine templateEngine;
    private final RestTemplate restTemplate;

    @Value("${resend.api.key}")
    private String apiKey;

    @Value("${resend.api.url:https://api.resend.com}")
    private String apiUrl;

    @Value("${app.email.from}")
    private String fromEmail;

    @Value("${app.email.reply-to}")
    private String replyToEmail;

    // Sends run on the request thread, so a hung connection must not hold it for long
    public EmailService(TemplateEngine templateEngine, RestTemplateBuilder restTemplateBuilder) {
        this.templateEngine = templateEngine;
        this.restTemplate = restTemplateBuilder
                .connectTimeout(Duration.ofSeconds(3))
                .readTimeout(Duration.ofSeconds(10))
                .build();
    }

    /**
     * Sends an email confirmation with a verification link
     *
     * @param toEmail         Email address to send to
     * @param userName        User's display name
     * @param confirmationUrl URL for email verification
     */
    public void sendVerificationEmail(
            String toEmail,
            String userName,
            String confirmationUrl
    ) {
        try {
            Context context = new Context();
            context.setVariable("userName", userName);
            context.setVariable("confirmationUrl", confirmationUrl);

            String htmlBody = templateEngine.process("email-verification", context);

            sendEmail(toEmail, "AgSoln - Verify Your Email", htmlBody);

            log.info("Email confirmation sent successfully to: {}", LogMasking.email(toEmail));

        } catch (Exception ex) {
            log.error("Failed to send email confirmation to: {}", LogMasking.email(toEmail), ex);
        }
    }

    /**
     * Sends an OTP code via email
     *
     * @param toEmail  Email address to send to
     * @param userName User's display name
     * @param otpCode  The OTP code
     */
    public void sendOtp(
            String toEmail,
            String userName,
            String otpCode
    ) {
        try {
            validateOtpCode(otpCode);

            Context context = new Context();
            context.setVariable("userName", userName);
            context.setVariable("otp", otpCode);
            context.setVariable("otpDigits", otpCode.chars().mapToObj(Character::toString).toList());
            context.setVariable("expiryMinutes", 5);

            String htmlBody = templateEngine.process("login-otp", context);

            sendEmail(toEmail, "AgSoln - Login OTP Code", htmlBody);

            log.info("OTP email sent successfully to: {}", LogMasking.email(toEmail));

        } catch (Exception ex) {
            log.error("Failed to send OTP email to: {}", LogMasking.email(toEmail), ex);
        }
    }

    private void sendEmail(String toEmail, String subject, String htmlBody) throws IOException {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(apiKey);
        headers.setContentType(MediaType.APPLICATION_JSON);
        // The same key on every attempt, so a retry after a timeout can't send the email twice
        headers.set("Idempotency-Key", UUID.randomUUID().toString());

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(Map.of(
                "from", fromEmail,
                "to", List.of(toEmail),
                "reply_to", replyToEmail,
                "subject", subject,
                "html", htmlBody
        ), headers);

        // Rate limits (429) and Resend server errors are usually brief, so retry those a
        // couple of times. Anything else (bad key, unverified domain, bad address) won't
        // succeed on retry.
        for (int attempt = 1; ; attempt++) {
            try {
                restTemplate.postForEntity(apiUrl + "/emails", request, String.class);
                return;
            } catch (ResourceAccessException e) {
                if (attempt == MAX_SEND_ATTEMPTS) {
                    throw new IOException("Resend could not be reached", e);
                }
            } catch (HttpStatusCodeException e) {
                int status = e.getStatusCode().value();
                boolean retryable = status == 429 || status >= 500;
                if (!retryable || attempt == MAX_SEND_ATTEMPTS) {
                    throw new IOException("Resend API error: " + status + " - " + e.getResponseBodyAsString());
                }
                log.warn("Resend answered {} on attempt {}; retrying", status, attempt);
            }
            pauseBeforeRetry(attempt);
        }
    }

    // 250 ms, then 1 s: short, because the request thread waits for the email
    private static void pauseBeforeRetry(int attempt) throws IOException {
        try {
            Thread.sleep(attempt == 1 ? 250 : 1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while retrying an email", e);
        }
    }

    /**
     * Validates OTP code format
     */
    static void validateOtpCode(String otpCode) {
        // Length follows app.otp.length (4 to 6)
        if (otpCode == null || !otpCode.matches("\\d{4,8}")) {
            throw new IllegalArgumentException("OTP code must be 4 to 8 digits");
        }
    }
}
