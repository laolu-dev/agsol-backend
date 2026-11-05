package com.tmdc.agsol.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tmdc.agsol.exception.JwtAuthenticationException;
import com.tmdc.agsol.repositories.FarmerAuthState;
import com.tmdc.agsol.repositories.FarmerRepository;
import com.tmdc.agsol.responses.AuthenticatedFarmer;
import com.tmdc.agsol.services.JwtService;
import com.tmdc.agsol.services.JwtService.AccessToken;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    /**
     * Endpoints that never require a JWT. Shared with SecurityConfiguration so the
     * filter and the authorization rules cannot drift apart.
     */
    public static final String[] PUBLIC_PATHS = {
            "/api/v1/auth/sign-up",
            "/api/v1/auth/confirm-email",
            "/api/v1/auth/resend-code",
            "/api/v1/auth/resend-verification-email",
            "/api/v1/auth/login/**",
            "/internal/cron/**",
            "/error",
            "/actuator/health",
            "/actuator/health/**"
    };

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final JwtService jwtService;
    private final FarmerRepository farmerRepository;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        // Skip authentication for public endpoints
        if (isPublicEndpoint(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = resolveToken(request);

        if (token == null) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            AccessToken accessToken = jwtService.parseAccessToken(token);

            // Only the columns checked here, not the whole farmer
            FarmerAuthState user = farmerRepository.findAuthStateById(accessToken.userId())
                    .orElseThrow(() -> new JwtAuthenticationException("User not found"));

            if (!user.emailVerified() || !user.accountEnabled()) {
                throw new JwtAuthenticationException("Account inactive");
            }

            if (user.tokensValidAfter() != null && accessToken.issuedAt().isBefore(user.tokensValidAfter())) {
                throw new JwtAuthenticationException("Session has ended. Please log in again.");
            }

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            new AuthenticatedFarmer(accessToken.userId(), accessToken.email(), user.status()),
                            null,
                            Collections.emptyList()
                    );

            authentication.setDetails(
                    new WebAuthenticationDetailsSource().buildDetails(request)
            );

            SecurityContextHolder.getContext().setAuthentication(authentication);
            filterChain.doFilter(request, response);

        } catch (JwtAuthenticationException ex) {
            log.warn("JWT authentication failed: {}", ex.getMessage());
            writeError(request, response, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized", ex.getMessage());
        } catch (JwtException | IllegalArgumentException ex) {
            // Expired, forged, malformed, or signed by us but missing claims
            log.warn("JWT authentication failed: {}", ex.getMessage());
            writeError(request, response, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized", "Invalid token");
        }
    }


    private String resolveToken(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }

        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if ("ACCESS_TOKEN".equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }

        return null;
    }

    private boolean isPublicEndpoint(HttpServletRequest request) {
        String path = request.getRequestURI();
        for (String pattern : PUBLIC_PATHS) {
            if (PATH_MATCHER.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }

    /** JSON error body shared with the authentication entry point and access-denied handler. */
    static void writeError(
            HttpServletRequest request,
            HttpServletResponse response,
            int status,
            String error,
            String message
    ) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");

        Map<String, Object> errorResponse = new HashMap<>();
        errorResponse.put("error", error);
        errorResponse.put("message", message);
        errorResponse.put("timestamp", Instant.now().toString());
        errorResponse.put("path", request.getRequestURI());

        response.getWriter().write(OBJECT_MAPPER.writeValueAsString(errorResponse));
    }
}
