package com.huebid.backend.product.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * GET-only public catalog chain. Existing authenticated chain keeps protecting
 * all account/admin endpoints and every non-GET product request.
 */
@Configuration
public class SanPhamPublicSecurityConfig {
    @Bean
    @Order(1)
    SecurityFilterChain publicProductChain(HttpSecurity http) throws Exception {
        http.securityMatcher(request -> {
            if (!"GET".equals(request.getMethod())) return false;
            String uri = request.getRequestURI();
            return "/api/v1/products".equals(uri)
                    || uri.matches("^/api/v1/products/[0-9]+$");
        });
        http.csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }
}
