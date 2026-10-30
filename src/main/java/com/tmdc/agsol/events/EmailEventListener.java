package com.tmdc.agsol.events;

import com.tmdc.agsol.services.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends emails only once the database transaction that created the token/OTP has
 * committed, and does so on the request thread. Serverless instances may be
 * frozen as soon as the response is sent, so emails must not be fire-and-forget.
 */
@Component
@RequiredArgsConstructor
public class EmailEventListener {
    private final EmailService emailService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onVerificationEmailRequested(VerificationEmailRequested event) {
        emailService.sendVerificationEmail(event.email(), event.userName(), event.confirmationUrl());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onLoginOtpRequested(LoginOtpRequested event) {
        emailService.sendOtp(event.email(), event.userName(), event.otpCode());
    }
}
