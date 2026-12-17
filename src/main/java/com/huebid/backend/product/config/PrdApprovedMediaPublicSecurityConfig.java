package com.huebid.backend.product.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/** Permits ONLY a public GET of explicitly approved media. The controller rechecks SQL state. */
@Configuration
public class PrdApprovedMediaPublicSecurityConfig {
    @Bean
    @Order(0)
    SecurityFilterChain prdApprovedMediaGetChain(HttpSecurity http) throws Exception {
        http.securityMatcher(request->"GET".equals(request.getMethod())
                &&request.getRequestURI().matches("^/api/v1/products/[0-9]+/files/[0-9]+$"));
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth->auth.anyRequest().permitAll());
        return http.build();
    }
}
