package com.huebid.backend.account.controller;

import com.huebid.backend.account.ekyc.MockEkycVerificationProvider;
import com.huebid.backend.common.api.ApiResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Explicitly a development-only API. Never package as a real identity verifier. */
@RestController
@Profile("dev & ekyc-mock & !ekyc-provider & !prod")
@RequestMapping("/api/v1/dev/ekyc-mock")
public class EkycMockDemoController {
    private final MockEkycVerificationProvider mock;

    public EkycMockDemoController(MockEkycVerificationProvider mock) {
        this.mock = mock;
    }

    public record ScenarioRequest(String scenario) { }
    public record DemoStatus(String mode, String scenario, String fakeCccd,
                             String fakeName, String fakeBirthDate) { }

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<DemoStatus>> status(@AuthenticationPrincipal Jwt jwt) {
        Long id = Long.valueOf(jwt.getSubject());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(statusFor(id)));
    }

    @PostMapping("/scenario")
    public ResponseEntity<ApiResponse<DemoStatus>> scenario(
            @AuthenticationPrincipal Jwt jwt, @RequestBody ScenarioRequest request) {
        Long id = Long.valueOf(jwt.getSubject());
        mock.configureScenario(id, request == null ? null : request.scenario());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(statusFor(id)));
    }

    private DemoStatus statusFor(Long userId) {
        return new DemoStatus("MOCK_NOT_REAL_IDENTITY_VERIFICATION",
                mock.scenarioFor(userId).name(),
                MockEkycVerificationProvider.syntheticCccd(userId),
                "HUEBID DEMO USER", "2000-01-01");
    }
}
