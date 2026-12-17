package com.huebid.backend.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/** Only publicly serves the static shell. Existing /api/v1 authorization remains unchanged. */
@Configuration
public class HueBidWebSecurityConfig {
    @Bean
    @Order(-30)
    public SecurityFilterChain hueBidStaticWebChain(HttpSecurity http) throws Exception {
        http.securityMatcher("/huebid/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.anyRequest().permitAll());
        return http.build();
    }
}
