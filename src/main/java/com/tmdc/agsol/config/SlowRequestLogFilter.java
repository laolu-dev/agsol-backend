package com.tmdc.agsol.config;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.sql.DataSource;
import java.io.IOException;
import java.time.Duration;

/**
 * Logs a warning for every request slower than app.slow-request-threshold, with the database
 * pool's counts at that moment. Instances scale to zero and each keeps its own numbers, so a
 * metrics endpoint would show little; a log line can be searched in Vercel instead. A warning
 * with "waiting" above 0 means requests were queueing for one of the few database connections.
 */
@Slf4j
@Component
// Runs inside RequestIdFilter, so the warning carries the request ID
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class SlowRequestLogFilter extends OncePerRequestFilter {
    private final Duration threshold;
    private final ObjectProvider<DataSource> dataSource;

    public SlowRequestLogFilter(
            @Value("${app.slow-request-threshold:1s}") Duration threshold,
            ObjectProvider<DataSource> dataSource
    ) {
        this.threshold = threshold;
        this.dataSource = dataSource;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        long start = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long millis = (System.nanoTime() - start) / 1_000_000;
            if (millis >= threshold.toMillis()) {
                // The path only: query strings can hold tokens (the email confirmation link)
                log.warn("Slow request: {} {} took {} ms, status {}; database pool: {}",
                        request.getMethod(), request.getRequestURI(), millis, response.getStatus(), poolState());
            }
        }
    }

    String poolState() {
        if (dataSource.getIfAvailable() instanceof HikariDataSource hikari) {
            HikariPoolMXBean pool = hikari.getHikariPoolMXBean();
            if (pool != null) {
                return String.format("%d active, %d idle, %d waiting, %d max",
                        pool.getActiveConnections(), pool.getIdleConnections(),
                        pool.getThreadsAwaitingConnection(), hikari.getMaximumPoolSize());
            }
        }
        return "not started";
    }
}
