package com.tmdc.agsol.config;

import io.sentry.Sentry;
import io.sentry.SentryOptions;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.function.Consumer;

/**
 * Sends unexpected errors to Sentry, tagged with the request ID so an event can be matched to
 * its log lines. Does nothing unless SENTRY_DSN is set, so local runs, tests and environments
 * without an account are unaffected.
 *
 * Each event is sent before the response, with a short wait: instances are frozen as soon as
 * they answer, so an event left in a background queue might never leave. Errors are rare, so
 * only failing requests pay for it.
 */
@Slf4j
@Component
public class ErrorReporter {
    private static final long FLUSH_TIMEOUT_MILLIS = 2000;

    private final String dsn;
    private final String environment;
    private boolean enabled;

    public ErrorReporter(
            @Value("${sentry.dsn:}") String dsn,
            @Value("${sentry.environment:${spring.profiles.active:local}}") String environment
    ) {
        this.dsn = dsn;
        this.environment = environment;
    }

    @PostConstruct
    void init() {
        init(options -> { });
    }

    /** Tests pass a customizer to capture events instead of sending them. */
    void init(Consumer<SentryOptions> customizer) {
        if (dsn == null || dsn.isBlank()) {
            log.debug("SENTRY_DSN not set; error reporting is off");
            return;
        }
        Sentry.init(options -> {
            options.setDsn(dsn);
            options.setEnvironment(environment);
            // No IP addresses, cookies or request bodies: they can hold tokens and personal data
            options.setSendDefaultPii(false);
            // Errors only; no performance tracing
            options.setTracesSampleRate(null);
            customizer.accept(options);
        });
        enabled = true;
        log.info("Error reporting to Sentry is on for environment {}", environment);
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** Reports an error that the user saw as a 500. The path has no query string, which can hold tokens. */
    public void report(Throwable error, String path) {
        if (!enabled) {
            return;
        }
        try {
            Sentry.withScope(scope -> {
                String requestId = MDC.get(RequestIdFilter.MDC_KEY);
                if (requestId != null) {
                    scope.setTag("requestId", requestId);
                }
                if (path != null) {
                    scope.setTag("path", path);
                }
                Sentry.captureException(error);
            });
            Sentry.flush(FLUSH_TIMEOUT_MILLIS);
        } catch (RuntimeException e) {
            // Reporting must never turn into a second failure for the user
            log.warn("Could not report an error to Sentry", e);
        }
    }

    @PreDestroy
    void close() {
        if (enabled) {
            Sentry.close();
            enabled = false;
        }
    }
}
