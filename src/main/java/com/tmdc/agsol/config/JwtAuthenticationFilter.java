package com.tmdc.agsol.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tmdc.agsol.responses.AuthenticatedUser;
import com.tmdc.agsol.exception.JwtAuthenticationException;
import com.tmdc.agsol.services.JwtService;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.SignatureException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;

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

        final String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            String jwt = authHeader.substring(7);
            authenticateRequest(jwt, request);
            filterChain.doFilter(request, response);

        } catch (JwtAuthenticationException e) {
            log.warn("JWT authentication failed: {}", e.getMessage());
            sendUnauthorizedResponse(response, e.getMessage());
        } catch (Exception e) {
            log.error("Unexpected error during JWT authentication", e);
            sendUnauthorizedResponse(response, "Authentication failed");
        }
    }

    private void authenticateRequest(String jwt, HttpServletRequest request) {
        // Already authenticated
        if (SecurityContextHolder.getContext().getAuthentication() != null) {
            return;
        }

        String email = extractAndValidateEmail(jwt);
        validateTokenStatus(jwt, email);
        validateAccountStatus(jwt);

        setAuthentication(jwt, email, request);
    }

    private String extractAndValidateEmail(String jwt) {
        try {
            String email = jwtService.extractEmail(jwt);
            if (email == null || email.isBlank()) {
                throw new JwtAuthenticationException("Invalid token: missing email");
            }
            return email;
        } catch (ExpiredJwtException e) {
            throw new JwtAuthenticationException("Token has expired");
        } catch (MalformedJwtException e) {
            throw new JwtAuthenticationException("Malformed token");
        } catch (SignatureException e) {
            throw new JwtAuthenticationException("Invalid token signature");
        } catch (Exception e) {
            throw new JwtAuthenticationException("Invalid token");
        }
    }

    private void validateTokenStatus(String jwt, String email) {
        if (!jwtService.isTokenValid(jwt, email)) {
            throw new JwtAuthenticationException("Token is invalid or expired");
        }
    }

    private void validateAccountStatus(String jwt) {
        boolean isVerified = jwtService.extractIsEmailVerified(jwt);
        boolean isEnabled = jwtService.extractIsAccountEnabled(jwt);

        if (!isVerified) {
            throw new JwtAuthenticationException("Email not verified");
        }

        if (!isEnabled) {
            throw new JwtAuthenticationException("Account is disabled");
        }
    }

    private void setAuthentication(String jwt, String email, HttpServletRequest request) {
        UUID userId = jwtService.extractUserId(jwt);

        AuthenticatedUser principal = new AuthenticatedUser(
                userId,
                email,
                true,
                true
        );

        UsernamePasswordAuthenticationToken authToken =
                new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        Collections.emptyList()
                );

        authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authToken);
    }

    private boolean isPublicEndpoint(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();

        // Add your public endpoints here
        return (path.startsWith("/api/auth/") &&
                (path.endsWith("/login") || path.endsWith("/register") || path.endsWith("/verify")))
                || path.startsWith("/api/public/")
                || (path.equals("/actuator/health") && "GET".equals(method));
    }

    private void sendUnauthorizedResponse(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");

        Map<String, Object> errorResponse = new HashMap<>();
        errorResponse.put("error", "Unauthorized");
        errorResponse.put("message", message);
        errorResponse.put("timestamp", Instant.now().toString());
        errorResponse.put("path", ((HttpServletRequest) response).getRequestURI());

        ObjectMapper mapper = new ObjectMapper();
        response.getWriter().write(mapper.writeValueAsString(errorResponse));
    }
}
