package com.huebid.backend.account.controller;

import com.huebid.backend.account.dto.EkycDraftResponse;
import com.huebid.backend.account.dto.EkycFaceSessionResponse;
import com.huebid.backend.account.dto.EkycOcrPreviewResponse;
import com.huebid.backend.account.dto.EkycSubmitRequest;
import com.huebid.backend.account.service.EkycReviewWorkflowService;
import com.huebid.backend.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** All operations are scoped to the authenticated user; no maNguoiDung in HTTP body. */
@RestController
@RequestMapping("/api/v1/account/ekyc")
public class EkycVerificationController {
    private final EkycReviewWorkflowService service;

    public EkycVerificationController(EkycReviewWorkflowService service) {
        this.service = service;
    }

    @PostMapping("/ocr/preview")
    public ResponseEntity<ApiResponse<EkycOcrPreviewResponse>> preview(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.previewOcr(Long.valueOf(jwt.getSubject()))));
    }

    @PostMapping("/face/session")
    public ResponseEntity<ApiResponse<EkycFaceSessionResponse>> start(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.startFaceSession(Long.valueOf(jwt.getSubject()))));
    }

    @PostMapping("/submit")
    public ResponseEntity<ApiResponse<EkycDraftResponse>> submit(@AuthenticationPrincipal Jwt jwt,
                                                                 @Valid @RequestBody EkycSubmitRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Ho so da duoc gui cho ADMIN kiem duyet",
                        service.submit(Long.valueOf(jwt.getSubject()), request)));
    }
}
