package com.tmdc.agsol.services;

import com.tmdc.agsol.enums.OtpType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class EmailService {
    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);

    // In production, use JavaMailSender or a service like SendGrid, AWS SES, etc.
    public void sendOtpEmail(String toEmail, String otpCode, OtpType otpType) {
        String subject = getEmailSubject(otpType);
        String body = getEmailBody(otpCode, otpType);

        // For now, just log it. In production, send actual email
        logger.info("========================================");
        logger.info("Sending OTP Email");
        logger.info("To: {}", toEmail);
        logger.info("Subject: {}", subject);
        logger.info("OTP Code: {}", otpCode);
        logger.info("Type: {}", otpType);
        logger.info("========================================");

        // TODO: Implement actual email sending
        // Example with JavaMailSender:
        // MimeMessage message = mailSender.createMimeMessage();
        // MimeMessageHelper helper = new MimeMessageHelper(message, true);
        // helper.setTo(toEmail);
        // helper.setSubject(subject);
        // helper.setText(body, true);
        // mailSender.send(message);
    }

    private String getEmailSubject(OtpType otpType) {
        return switch (otpType) {
            case EMAIL_VERIFICATION -> "Verify Your Email - OTP Code";
            case LOGIN -> "Login OTP Code";
            case PASSWORD_RESET -> "Reset Your Password - OTP Code";
        };
    }

    private String getEmailBody(String otpCode, OtpType otpType) {
        String message = switch (otpType) {
            case EMAIL_VERIFICATION ->
                    "Thank you for signing up! Please use the following OTP to verify your email:";
            case LOGIN ->
                    "Here is your OTP code to login:";
            case PASSWORD_RESET ->
                    "You requested to reset your password. Use the following OTP:";
        };

        return String.format("""
            <html>
            <body>
                <h2>%s</h2>
                <h1 style="color: #4CAF50;">%s</h1>
                <p>This code will expire in 10 minutes.</p>
                <p>If you didn't request this, please ignore this email.</p>
            </body>
            </html>
            """, message, otpCode);
    }
}