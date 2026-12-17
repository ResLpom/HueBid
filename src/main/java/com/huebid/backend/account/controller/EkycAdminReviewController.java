package com.huebid.backend.account.controller;

import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;

import com.huebid.backend.account.dto.EkycAdminDetail;
import com.huebid.backend.account.dto.EkycAdminListItem;
import com.huebid.backend.account.dto.EkycRejectRequest;
import com.huebid.backend.account.service.EkycAdminReviewService;
import com.huebid.backend.common.api.ApiResponse;

/** ADMIN token + live role check in service. Never accept adminId from request body. */
@RestController
@RequestMapping("/api/v1/admin/ekyc")
@PreAuthorize("hasRole('ADMIN')")
public class EkycAdminReviewController {
    private final EkycAdminReviewService service;

    public EkycAdminReviewController(EkycAdminReviewService service) { this.service = service; }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<EkycAdminListItem>>> queue(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.queue(userId(jwt), page, size)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<EkycAdminDetail>> detail(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.detail(userId(jwt), id)));
    }

    @GetMapping("/{id}/files/{side}")
    public ResponseEntity<byte[]> image(@AuthenticationPrincipal Jwt jwt,
                                        @PathVariable Long id, @PathVariable String side) {
        EkycAdminReviewService.EkycAdminImage file = service.image(userId(jwt), id, side);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.bytes());
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<ApiResponse<EkycAdminDetail>> approve(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Da phe duyet ho so eKYC", service.approve(userId(jwt), id)));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<ApiResponse<EkycAdminDetail>> reject(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody EkycRejectRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Da tu choi ho so eKYC", service.reject(userId(jwt), id, request.lyDo())));
    }

    private Long userId(Jwt jwt) { return Long.valueOf(jwt.getSubject()); }
}
