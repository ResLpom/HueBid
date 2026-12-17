package com.huebid.backend.account.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.huebid.backend.account.dto.EkycDraftResponse;
import com.huebid.backend.account.service.EkycDraftService;
import com.huebid.backend.common.api.ApiResponse;

/** Account ID is taken only from the validated JWT, never from the request body. */
@RestController
@RequestMapping("/api/v1/account/ekyc")
public class EkycDraftController {
    private final EkycDraftService service;

    public EkycDraftController(EkycDraftService service) {
        this.service = service;
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<EkycDraftResponse>> me(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(ApiResponse.success(service.current(userId(jwt))));
    }

    @PostMapping("/draft")
    public ResponseEntity<ApiResponse<EkycDraftResponse>> draft(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(ApiResponse.success("Đã mở hồ sơ nháp eKYC",
                service.createOrOpenDraft(userId(jwt))));
    }

    @PostMapping(value = "/files/{side}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<EkycDraftResponse>> upload(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String side,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.success("Đã lưu ảnh ở vùng riêng tư",
                service.uploadImage(userId(jwt), side, file)));
    }

    private Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
