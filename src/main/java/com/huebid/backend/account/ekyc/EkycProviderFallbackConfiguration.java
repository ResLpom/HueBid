package com.huebid.backend.account.ekyc;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Explicitly fail closed until an audited provider is configured.
 * Activate profile 'ekyc-provider' only after installing a real provider adapter.
 */
@Configuration
public class EkycProviderFallbackConfiguration {
    @Bean
    @Profile("!ekyc-provider")
    EkycVerificationProvider ekycVerificationProvider() {
        return new UnconfiguredEkycProvider();
    }
}
