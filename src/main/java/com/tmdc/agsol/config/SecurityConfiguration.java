package com.tmdc.agsol.config;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@RequiredArgsConstructor
public class SecurityConfiguration {
    private final JwtAuthenticationFilter jwtAuthFilter;

    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        http
                // ❌ Disable defaults
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)

                // ❌ CSRF disabled (JWT + API)
                // If you later add refresh cookies → re-enable with CookieCsrfTokenRepository
                .csrf(AbstractHttpConfigurer::disable)

                // ✅ CORS (required for Flutter Web + cookies)
                .cors(Customizer.withDefaults())

                // ✅ Stateless API
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )

                // ✅ Authorization rules
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(JwtAuthenticationFilter.PUBLIC_PATHS).permitAll()
                        .anyRequest().authenticated()
                )

                // JSON 401 when no credentials were sent, JSON 403 when access is refused
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, e) -> JwtAuthenticationFilter.writeError(
                                request, response, HttpServletResponse.SC_UNAUTHORIZED,
                                "Unauthorized", "Authentication required"))
                        .accessDeniedHandler((request, response, e) -> JwtAuthenticationFilter.writeError(
                                request, response, HttpServletResponse.SC_FORBIDDEN,
                                "Forbidden", "Access denied"))
                )

                // ✅ Custom JWT Cookie Filter
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        configuration.setAllowedOrigins(
                Arrays.stream(allowedOrigins.split(","))
                        .map(String::trim)
                        .filter(origin -> !origin.isEmpty())
                        .toList()
        );

        configuration.setAllowedMethods(List.of(
                "GET", "POST", "PUT", "DELETE", "PATCH"
        ));

        configuration.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "X-Requested-With",
                "Accept",
                "Origin"
        ));

        // ⚠️ IMPORTANT: expose Set-Cookie if needed
        configuration.setExposedHeaders(List.of(
                "Set-Cookie",
                RequestIdFilter.HEADER
        ));

        // ✅ REQUIRED for cookies
        configuration.setAllowCredentials(true);

        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
