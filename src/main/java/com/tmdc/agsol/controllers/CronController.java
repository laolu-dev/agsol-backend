package com.tmdc.agsol.controllers;

import com.tmdc.agsol.services.AbandonedUploadCleanup;
import com.tmdc.agsol.services.OtpService;
import com.tmdc.agsol.services.VerificationTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Scheduled jobs, triggered by Vercel Cron (see vercel.json).
 * Instances scale to zero, so in-process @Scheduled jobs cannot be relied on.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/cron")
public class CronController {
    private final VerificationTokenService verificationTokenService;
    private final OtpService otpService;
    private final AbandonedUploadCleanup abandonedUploadCleanup;

    @Value("${app.cron.secret}")
    private String cronSecret;

    @GetMapping("/cleanup")
    public ResponseEntity<Void> cleanup(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        if (!isAuthorized(authorization)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        verificationTokenService.deleteExpiredTokens();
        otpService.deleteExpiredCodes();
        // Last, so a storage outage doesn't stop the database cleanup
        abandonedUploadCleanup.deleteAbandonedUploads();
        log.info("Cron cleanup completed");

        return ResponseEntity.noContent().build();
    }

    private boolean isAuthorized(String authorization) {
        if (cronSecret == null || cronSecret.isBlank() || authorization == null) {
            return false;
        }
        byte[] expected = ("Bearer " + cronSecret).getBytes(StandardCharsets.UTF_8);
        byte[] actual = authorization.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }
}
