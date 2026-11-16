package com.tmdc.agsol.config;

import io.sentry.SentryEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class ErrorReporterTests {
    private ErrorReporter reporter;

    @AfterEach
    void closeSentry() {
        if (reporter != null) {
            reporter.close();
        }
        MDC.clear();
    }

    @Test
    void withoutADsnNothingIsSent() {
        reporter = new ErrorReporter("", "test");
        reporter.init();

        assertThat(reporter.isEnabled()).isFalse();
        assertThatCode(() -> reporter.report(new IllegalStateException("boom"), "/api/v1/x"))
                .doesNotThrowAnyException();
    }

    @Test
    void reportsCarryTheRequestIdAndPathButNoPersonalData() {
        List<SentryEvent> sent = new CopyOnWriteArrayList<>();
        reporter = new ErrorReporter("https://public-key@sentry.example.com/1", "dev");
        // Capture events instead of sending them
        reporter.init(options -> options.setBeforeSend((event, hint) -> {
            sent.add(event);
            return null;
        }));
        MDC.put(RequestIdFilter.MDC_KEY, "req-123");

        reporter.report(new IllegalStateException("boom"), "/api/v1/farms/1");

        assertThat(reporter.isEnabled()).isTrue();
        assertThat(sent).singleElement().satisfies(event -> {
            assertThat(event.getTag("requestId")).isEqualTo("req-123");
            assertThat(event.getTag("path")).isEqualTo("/api/v1/farms/1");
            assertThat(event.getEnvironment()).isEqualTo("dev");
            assertThat(event.getThrowable()).hasMessage("boom");
            // Sentry adds an anonymous installation ID; nothing that identifies a person
            if (event.getUser() != null) {
                assertThat(event.getUser().getEmail()).isNull();
                assertThat(event.getUser().getIpAddress()).isNull();
                assertThat(event.getUser().getUsername()).isNull();
            }
        });
    }
}
