package com.aegiscare.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.aegiscare.security.AccountAwareJwtAuthenticationConverter;
import com.aegiscare.security.AuditTrail;
import com.aegiscare.security.AccessAuditFilter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.core.env.Environment;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecretKey jwtSecretKey(@Value("${aegiscare.security.jwt.secret:}") String secret) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) {
            throw new IllegalStateException("AEGISCARE_JWT_SECRET must contain at least 32 UTF-8 bytes. Generate a unique secret before starting AegisCare.");
        }
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSecretKey) {
        return NimbusJwtDecoder.withSecretKey(jwtSecretKey).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${aegiscare.cors.allowed-origins}") String allowedOrigins) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim).filter(value -> !value.isBlank()).toList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        configuration.setExposedHeaders(List.of("WWW-Authenticate"));
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, Environment environment, AuditTrail audit,
                                             AccountAwareJwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
        return http
                .addFilterAfter(new AccessAuditFilter(audit), BearerTokenAuthenticationFilter.class)
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers
                        .frameOptions(frame -> frame.deny())
                        .contentTypeOptions(Customizer.withDefaults())
                        .referrerPolicy(referrer -> referrer.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
                .authorizeHttpRequests(auth -> {
                    auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/request-reset", "/api/v1/auth/prepare",
                                "/api/v1/auth/finish", "/api/v1/auth/replace-device").permitAll()
                        .requestMatchers("/api/v1/system/health", "/api/v1/auth/login", "/error").permitAll()
                        .requestMatchers("/api/v1/auth/me", "/api/v1/auth/logout").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/hospitals", "/api/v1/admin/audit").hasAnyRole("ADMIN", "CLINIC_ADMIN")
                        .requestMatchers("/api/v1/admin/users", "/api/v1/admin/users/**", "/api/v1/admin/doctors")
                            .hasAnyRole("ADMIN", "CLINIC_ADMIN")
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN");
                    String[] scheduling = {"/api/v1/coordination/doctors", "/api/v1/coordination/appointments",
                            "/api/v1/coordination/appointments/**"};
                    if (DeploymentPolicy.hosted(environment)) {
                        auth.requestMatchers(scheduling).hasAnyRole("CLINIC_ADMIN", "RECEPTIONIST", "CLINICIAN", "COORDINATOR")
                                .anyRequest().denyAll();
                        return;
                    }
                    auth.requestMatchers(scheduling).hasAnyRole("ADMIN", "CLINIC_ADMIN", "RECEPTIONIST", "CLINICIAN", "COORDINATOR")
                            .requestMatchers("/api/v1/ai/**", "/api/v1/triage/**", "/api/v1/voice/**",
                                    "/api/v1/dashboard/**", "/api/v1/analytics/**", "/api/v1/emergency/**",
                                    "/api/v1/coordination/queue", "/api/v1/coordination/summary").hasAnyRole("ADMIN", "CLINICIAN")
                            .anyRequest().denyAll();
                })
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> {
                            response.setStatus(401);
                            response.setContentType("application/json");
                            response.getWriter().write("{\"error\":\"unauthorized\",\"message\":\"Authentication is required or the access token is invalid\"}");
                        })
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(403);
                            response.setContentType("application/json");
                            response.getWriter().write("{\"error\":\"forbidden\",\"message\":\"Your account does not have permission to perform this action\"}");
                        }))
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
                .build();
    }
}
