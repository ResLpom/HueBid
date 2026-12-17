package com.huebid.backend.product.controller;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.product.draft.SellerDraftPage;
import com.huebid.backend.product.draft.SellerDraftRequest;
import com.huebid.backend.product.draft.SellerDraftResponse;
import com.huebid.backend.product.draft.SellerDraftService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** These routes are NOT covered by PRD-01's public GET-only security chain. */
@RestController
@RequestMapping("/api/v1/seller/products")
public class SellerDraftController {
    private final SellerDraftService service;

    public SellerDraftController(SellerDraftService service) { this.service = service; }

    @PostMapping("/draft")
    public ResponseEntity<ApiResponse<SellerDraftResponse>> create(
            @AuthenticationPrincipal Jwt jwt, @RequestBody SellerDraftRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Da luu ban nhap", service.create(userId(jwt), body)));
    }

    @PutMapping("/{assetId}/draft")
    public ResponseEntity<ApiResponse<SellerDraftResponse>> update(
            @AuthenticationPrincipal Jwt jwt, @PathVariable long assetId,
            @RequestBody SellerDraftRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Da cap nhat ban nhap",
                service.update(userId(jwt), assetId, body)));
    }

    @GetMapping("/mine")
    public ResponseEntity<ApiResponse<SellerDraftPage>> mine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return ResponseEntity.ok(ApiResponse.success(service.list(userId(jwt), page, size)));
    }

    @GetMapping("/{assetId}")
    public ResponseEntity<ApiResponse<SellerDraftResponse>> detail(
            @AuthenticationPrincipal Jwt jwt, @PathVariable long assetId) {
        return ResponseEntity.ok(ApiResponse.success(service.get(userId(jwt), assetId)));
    }

    private static long userId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
