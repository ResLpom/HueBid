package com.huebid.backend.product.controller;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.product.draft.SellerDraftResponse;
import com.huebid.backend.product.review.PrdReviewService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/seller/products")
public class PrdReviewSellerController {
    private final PrdReviewService service;
    public PrdReviewSellerController(PrdReviewService service) { this.service=service; }

    @PostMapping("/{assetId}/submit")
    public ResponseEntity<ApiResponse<SellerDraftResponse>> submit(
            @AuthenticationPrincipal Jwt jwt,@PathVariable long assetId) {
        return ResponseEntity.ok(ApiResponse.success("Da gui yeu cau kiem duyet",
                service.submit(Long.parseLong(jwt.getSubject()),assetId)));
    }
}
