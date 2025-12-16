package com.tmdc.agsol.services;

import com.sendgrid.Method;
import com.sendgrid.Request;
import com.sendgrid.Response;
import com.sendgrid.SendGrid;
import com.sendgrid.helpers.mail.Mail;
import com.sendgrid.helpers.mail.objects.Content;
import com.sendgrid.helpers.mail.objects.Email;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {
    //    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;

    @Value("${sendgrid.api.key}")
    private String sendGridApiKey;

    @Value("${app.email.from}")
    private String fromEmail;

    @Value("${app.email.reply-to}")
    private String replyToEmail;

    /**
     * Sends an email confirmation with a verification link
     *
     * @param toEmail         Email address to send to
     * @param userName        User's display name
     * @param confirmationUrl URL for email verification
     */
    @Async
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
     */
    @Async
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
            context.setVariable("expiryMinutes", 5);

            String templateName = "login-otp";
            String htmlBody = templateEngine.process(templateName, context);

            sendEmail(toEmail, "AgSoln - Login OTP Code", htmlBody);

            log.info("OTP email sent successfully to: {}", toEmail);
            CompletableFuture.completedFuture(true);

        } catch (Exception ex) {
            log.error("Failed to send OTP email to: {}", toEmail, ex);
            CompletableFuture.completedFuture(false);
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

        SendGrid sg = new SendGrid(sendGridApiKey);
        Request request = new Request();

        request.setMethod(Method.POST);
        request.setEndpoint("mail/send");
        request.setBody(mail.build());

        Response response = sg.api(request);

        if (response.getStatusCode() >= 400) {
            throw new IOException("SendGrid API error: " + response.getStatusCode() + " - " + response.getBody());
        }
    }

//    /**
//     * Core method to send emails
//     */
//    private void sendEmail(String toEmail, String subject, String htmlBody) throws MessagingException {
//        MimeMessage message = mailSender.createMimeMessage();
//        MimeMessageHelper helper = new MimeMessageHelper(
//                message,
//                MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
//                StandardCharsets.UTF_8.name()
//        );
//
//        helper.setTo(toEmail);
//        helper.setSubject(subject);
//        helper.setText(htmlBody, true);
//        helper.setFrom(fromEmail);
//        helper.setReplyTo(replyToEmail);
//
//        mailSender.send(message);
//    }

    /**
     * Validates OTP code format
     */
    private void validateOtpCode(String otpCode) {
        if (otpCode == null || otpCode.length() != 4 || !otpCode.matches("\\d{4}")) {
            throw new IllegalArgumentException("OTP code must be exactly 4 digits");
        }
    }
}