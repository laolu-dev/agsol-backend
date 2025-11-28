package com.tmdc.agsol.services;

import com.tmdc.agsol.enums.OtpType;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {
    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;

    @Value("${app.email.from:noreply@agsoln.com}")
    private String fromEmail;

    @Value("${app.email.reply-to:support@agsoln.com}")
    private String replyToEmail;

    /**
     * Sends an email confirmation with a verification link
     *
     * @param toEmail         Email address to send to
     * @param userName        User's display name
     * @param confirmationUrl URL for email verification
     * @param type            Type of OTP operation
     */
    @Async
    public void sendEmailConfirmation(
            String toEmail,
            String userName,
            String confirmationUrl,
            OtpType type
    ) {
        try {
            Context context = new Context();
            context.setVariable("userName", userName);
            context.setVariable("confirmationUrl", confirmationUrl);

            String templateName = getTemplateName(type);
            String htmlBody = templateEngine.process(templateName, context);

            sendEmail(toEmail, getEmailSubject(type), htmlBody);

            log.info("Email confirmation sent successfully to: {}", toEmail);
            CompletableFuture.completedFuture(true);

        } catch (Exception ex) {
            log.error("Failed to send email confirmation to: {}", toEmail, ex);
            CompletableFuture.completedFuture(false);
        }
    }

    /**
     * Sends an OTP code via email
     *
     * @param toEmail  Email address to send to
     * @param userName User's display name
     * @param otpCode  The OTP code
     * @param type     Type of OTP operation
     */
    @Async
    public void sendOtpEmail(
            String toEmail,
            String userName,
            String otpCode,
            OtpType type
    ) {
        try {
            validateOtpCode(otpCode);

            Context context = new Context();
            context.setVariable("userName", userName);
            context.setVariable("otp", otpCode);
            context.setVariable("expiryMinutes", 5);

            String templateName = getTemplateName(type);
            String htmlBody = templateEngine.process(templateName, context);

            sendEmail(toEmail, getEmailSubject(type), htmlBody);

            log.info("OTP email sent successfully to: {} for type: {}", toEmail, type);
            CompletableFuture.completedFuture(true);

        } catch (Exception ex) {
            log.error("Failed to send OTP email to: {} for type: {}", toEmail, type, ex);
            CompletableFuture.completedFuture(false);
        }
    }

    /**
     * Core method to send emails
     */
    private void sendEmail(String toEmail, String subject, String htmlBody) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(
                message,
                MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                StandardCharsets.UTF_8.name()
        );

        helper.setTo(toEmail);
        helper.setSubject(subject);
        helper.setText(htmlBody, true);
        helper.setFrom(fromEmail);
        helper.setReplyTo(replyToEmail);

        mailSender.send(message);
    }

    /**
     * Validates OTP code format
     */
    private void validateOtpCode(String otpCode) {
        if (otpCode == null || otpCode.length() != 4 || !otpCode.matches("\\d{4}")) {
            throw new IllegalArgumentException("OTP code must be exactly 4 digits");
        }
    }

    /**
     * Gets the appropriate template name based on OTP type
     */
    private String getTemplateName(OtpType otpType) {
        return switch (otpType) {
            case EMAIL_VERIFICATION -> "email-verification-otp";
            case LOGIN -> "login-otp";
        };
    }

    /**
     * Gets the email subject based on OTP type
     */
    private String getEmailSubject(OtpType otpType) {
        return switch (otpType) {
            case EMAIL_VERIFICATION -> "AgSoln - Verify Your Email";
            case LOGIN -> "AgSoln - Login OTP Code";
        };
    }
}