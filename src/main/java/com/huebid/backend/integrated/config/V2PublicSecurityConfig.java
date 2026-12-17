package com.huebid.backend.integrated.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class V2PublicSecurityConfig {
    /** First chain serves only public GETs, all mutation endpoints remain JWT protected. */
    @Bean @Order(1)
    public SecurityFilterChain v2PublicGet(HttpSecurity http) throws Exception {
        return http.securityMatcher(req -> {
                    if (!"GET".equals(req.getMethod())) return false;
                    String path = req.getRequestURI();
                    return path.equals("/api/v1/auctions") ||
                            path.matches("/api/v1/auctions/[0-9]+") ||
                            path.matches("/api/v1/auctions/[0-9]+/bids") ||
                            path.matches("/api/v1/auctions/[0-9]+/stream") ||
                            path.equals("/api/v1/search/products") ||
                            path.equals("/api/v1/search/products/advanced") ||
                            path.equals("/api/v1/product-categories/public");
                })
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a->a.anyRequest().permitAll()).build();
    }
}
