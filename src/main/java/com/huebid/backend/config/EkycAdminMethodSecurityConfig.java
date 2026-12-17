package com.huebid.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/** Activates @PreAuthorize on ADMIN endpoints without replacing SecurityConfig. */
@Configuration
@EnableMethodSecurity
public class EkycAdminMethodSecurityConfig { }
