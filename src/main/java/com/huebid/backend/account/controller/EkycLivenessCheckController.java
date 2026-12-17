package com.huebid.backend.account.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.huebid.backend.account.dto.EkycLivenessResultResponse;
import com.huebid.backend.account.service.EkycLivenessCheckService;
import com.huebid.backend.common.api.ApiResponse;

/** A diagnostic endpoint; it never changes database eKYC status. */
@RestController
@RequestMapping("/api/v1/account/ekyc")
public class EkycLivenessCheckController {
    private final EkycLivenessCheckService service;

    public EkycLivenessCheckController(EkycLivenessCheckService service) {
        this.service = service;
    }

    @PostMapping(value = "/face/liveness/check", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<EkycLivenessResultResponse>> check(
            @AuthenticationPrincipal Jwt jwt, @RequestPart("video") MultipartFile video) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Ket qua kiem tra FPT.AI; chua du dieu kien gui duyet",
                        service.check(Long.valueOf(jwt.getSubject()), video)));
    }
}
