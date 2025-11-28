package com.tmdc.agsol.config;

import com.tmdc.agsol.dtos.AuthenticatedUser;
import com.tmdc.agsol.repositories.AuthenticationRepository;
import com.tmdc.agsol.services.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final AuthenticationRepository userRepository;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        final String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String jwt = authHeader.substring(7);
        String userEmail;

        String email;
        try {
            email = jwtService.extractEmail(jwt);
        } catch (Exception e) {
            sendUnauthorizedResponse(response, "Invalid JWT token");
            return;
        }

        if (email != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            if (!jwtService.isTokenValid(jwt, email)) {
                sendUnauthorizedResponse(response, "Token has expired");
                return;
            }

            boolean isVerified = jwtService.extractIsEmailVerified(jwt);
            boolean isEnabled = jwtService.extractIsAccountEnabled(jwt);

            if (!isVerified) {
                sendUnauthorizedResponse(response, "Email is not verified");
                return;
            }

            if (!isEnabled) {
                sendUnauthorizedResponse(response, "Account is disabled");
                return;
            }
            AuthenticatedUser principal = new AuthenticatedUser(
                    jwtService.extractUserId(jwt),
                    email,
                    true,
                    true
            );

            UsernamePasswordAuthenticationToken authToken =
                    new UsernamePasswordAuthenticationToken(
                            principal,
                            null,
                            Collections.emptyList() // NO ROLES
                    );

            authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

            SecurityContextHolder.getContext().setAuthentication(authToken);
        }

        filterChain.doFilter(request, response);
    }

    private void sendUnauthorizedResponse(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\": \"" + message + "\"}");
    }
}
