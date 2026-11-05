package com.tmdc.agsol.services;

import com.tmdc.agsol.config.LogMasking;
import com.sendgrid.Method;
import com.sendgrid.Request;
import com.sendgrid.Response;
import com.sendgrid.SendGrid;
import com.sendgrid.helpers.mail.Mail;
import com.sendgrid.helpers.mail.objects.Content;
import com.sendgrid.helpers.mail.objects.Email;
import lombok.extern.slf4j.Slf4j;
import jakarta.annotation.PostConstruct;
import com.sendgrid.Client;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.impl.client.HttpClients;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.io.IOException;

@Slf4j
@Service
public class EmailService {
    private final TemplateEngine templateEngine;
    private static final int MAX_SEND_ATTEMPTS = 3;

    private SendGrid sendGrid;

    @Value("${sendgrid.api.key}")
    private String sendGridApiKey;

    @Value("${app.email.from}")
    private String fromEmail;

    @Value("${app.email.reply-to}")
    private String replyToEmail;

    public EmailService(TemplateEngine templateEngine) {
        this.templateEngine = templateEngine;
    }

    // The default SendGrid client has no timeouts, so a hung connection would hold the
    // request thread indefinitely
    @PostConstruct
    void init() {
        RequestConfig timeouts = RequestConfig.custom()
                .setConnectTimeout(3_000)
                .setConnectionRequestTimeout(3_000)
                .setSocketTimeout(10_000)
                .build();
        this.sendGrid = new SendGrid(sendGridApiKey,
                new Client(HttpClients.custom().setDefaultRequestConfig(timeouts).build()));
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

            String templateName = "email-verification";
            String htmlBody = templateEngine.process(templateName, context);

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

            String templateName = "login-otp";
            String htmlBody = templateEngine.process(templateName, context);

            sendEmail(toEmail, "AgSoln - Login OTP Code", htmlBody);

            log.info("OTP email sent successfully to: {}", LogMasking.email(toEmail));

        } catch (Exception ex) {
            log.error("Failed to send OTP email to: {}", LogMasking.email(toEmail), ex);
        }
    }

    /**
     * Core method to send emails using SendGrid HTTP API
     */
    private void sendEmail(String toEmail, String subject, String htmlBody) throws IOException {
        Email from = new Email(fromEmail);
        Email to = new Email(toEmail);
        Content content = new Content("text/html", htmlBody);
        Mail mail = new Mail(from, subject, to, content);

        // Optional: set reply-to
        mail.setReplyTo(new Email(replyToEmail));

        Request request = new Request();

        request.setMethod(Method.POST);
        request.setEndpoint("mail/send");
        request.setBody(mail.build());

        // Rate limits (429) and SendGrid server errors are usually brief, so retry those a
        // couple of times. Anything else (bad key, bad address) won't succeed on retry.
        for (int attempt = 1; ; attempt++) {
            Response response;
            try {
                response = sendGrid.api(request);
            } catch (IOException e) {
                if (attempt == MAX_SEND_ATTEMPTS) throw e;
                pauseBeforeRetry(attempt);
                continue;
            }

            int status = response.getStatusCode();
            if (status < 400) {
                return;
            }

            boolean retryable = status == 429 || status >= 500;
            if (!retryable || attempt == MAX_SEND_ATTEMPTS) {
                throw new IOException("SendGrid API error: " + status + " - " + response.getBody());
            }
            log.warn("SendGrid answered {} on attempt {}; retrying", status, attempt);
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
        // Length follows app.otp.length (4 or 6 today)
        if (otpCode == null || !otpCode.matches("\\d{4,8}")) {
            throw new IllegalArgumentException("OTP code must be 4 to 8 digits");
        }
    }
}