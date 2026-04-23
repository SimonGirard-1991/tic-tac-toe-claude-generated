package com.tictactoe.backend.config;

import com.tictactoe.backend.api.model.ErrorDTO;
import tools.jackson.databind.ObjectMapper;
import com.tictactoe.backend.session.SessionAuthenticationFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
public class SecurityConfig {

    private final AppProperties appProperties;
    private final SessionAuthenticationFilter sessionAuthenticationFilter;
    private final ObjectMapper objectMapper;

    public SecurityConfig(AppProperties appProperties,
                          SessionAuthenticationFilter sessionAuthenticationFilter,
                          ObjectMapper objectMapper) {
        this.appProperties = appProperties;
        this.sessionAuthenticationFilter = sessionAuthenticationFilter;
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Any provider under /auth/oauth/* is a login endpoint —
                        // the server validates the {provider} path segment and
                        // returns 400 for unknown ones. Keeping this as a single
                        // wildcard rule means adding a provider never requires a
                        // security-config change.
                        .requestMatchers(HttpMethod.POST, "/auth/oauth/*").permitAll()
                        // Logout just clears a client-side cookie — nothing to revoke
                        // server-side (stateless JWT). A leaked JWT remains valid
                        // until its `exp` regardless of logout. Documented here so
                        // a future reader doesn't assume logout does more.
                        .requestMatchers(HttpMethod.POST, "/auth/logout").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(e -> e.authenticationEntryPoint(jsonAuthEntryPoint()))
                .addFilterBefore(sessionAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);
        return http.build();
    }

    private AuthenticationEntryPoint jsonAuthEntryPoint() {
        return (req, res, ex) -> {
            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
            res.setCharacterEncoding("UTF-8");
            objectMapper.writeValue(res.getOutputStream(),
                    new ErrorDTO("UNAUTHORIZED", "Missing or invalid session."));
        };
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(List.of(appProperties.frontendOrigin()));
        cfg.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        // "*" is safe with setAllowCredentials(true) as long as AllowedOrigins
        // is a concrete list (not "*"). Kept liberal so the frontend can add
        // future headers (e.g. X-CSRF-Token) without a preflight failure.
        cfg.setAllowedHeaders(List.of("*"));
        cfg.setAllowCredentials(true);
        cfg.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }
}
