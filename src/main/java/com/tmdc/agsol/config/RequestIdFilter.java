package com.tmdc.agsol.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Tags every log line written during a request with one ID, and returns it to the client as
 * X-Request-Id, so an error a user reports can be found in the logs. Uses Vercel's request
 * ID when present, so the ID also matches Vercel's own request logs.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {
    public static final String HEADER = "X-Request-Id";
    public static final String MDC_KEY = "requestId";

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        String requestId = firstUsable(request.getHeader("x-vercel-id"), request.getHeader(HEADER));
        if (requestId == null) {
            requestId = UUID.randomUUID().toString();
        }

        MDC.put(MDC_KEY, requestId);
        response.setHeader(HEADER, requestId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }

    // Client-supplied IDs are only trusted if short and plain, so they can't forge log lines
    private static String firstUsable(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && candidate.length() <= 128 && candidate.matches("[A-Za-z0-9:._-]+")) {
                return candidate;
            }
        }
        return null;
    }
}
