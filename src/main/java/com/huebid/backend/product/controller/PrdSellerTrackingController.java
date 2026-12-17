package com.huebid.backend.product.controller;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.product.tracking.PrdSellerTrackingDto;
import com.huebid.backend.product.tracking.PrdSellerTrackingService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/seller")
@PreAuthorize("hasRole('SELLER')")
public class PrdSellerTrackingController {
    private final PrdSellerTrackingService service;

    public PrdSellerTrackingController(PrdSellerTrackingService service) {
        this.service = service;
    }

    @GetMapping("/product-reviews")
    public ResponseEntity<ApiResponse<PrdSellerTrackingDto.Page<PrdSellerTrackingDto.Summary>>>
    list(@AuthenticationPrincipal Jwt jwt,
         @RequestParam(defaultValue = "0") int page,
         @RequestParam(defaultValue = "20") int size,
         @RequestParam(defaultValue = "ALL") String status) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.list(userId(jwt), page, size, status)));
    }

    @GetMapping("/product-reviews/{requestId}")
    public ResponseEntity<ApiResponse<PrdSellerTrackingDto.Detail>>
    detail(@AuthenticationPrincipal Jwt jwt, @PathVariable long requestId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.detail(userId(jwt), requestId)));
    }

    @GetMapping("/product-review-events")
    public ResponseEntity<ApiResponse<PrdSellerTrackingDto.Page<PrdSellerTrackingDto.Event>>>
    events(@AuthenticationPrincipal Jwt jwt,
           @RequestParam(defaultValue = "0") int page,
           @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.events(userId(jwt), page, size)));
    }

    private static long userId(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }
}
