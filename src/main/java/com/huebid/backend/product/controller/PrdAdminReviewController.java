package com.huebid.backend.product.controller;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.product.review.PrdReviewDto;
import com.huebid.backend.product.review.PrdReviewService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/admin/products/reviews")
@PreAuthorize("hasRole('ADMIN')")
public class PrdAdminReviewController {
    private final PrdReviewService service;
    public PrdAdminReviewController(PrdReviewService service) { this.service=service; }
    private static long id(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }

    @GetMapping
    public ResponseEntity<ApiResponse<PrdReviewDto.Page>> queue(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.queue(id(jwt),page,size)));
    }

    @GetMapping("/{requestId}")
    public ResponseEntity<ApiResponse<PrdReviewDto.Detail>> detail(@AuthenticationPrincipal Jwt jwt,
            @PathVariable long requestId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(service.detail(id(jwt),requestId)));
    }

    @GetMapping("/{requestId}/files/{fileId}/download")
    public ResponseEntity<Resource> download(@AuthenticationPrincipal Jwt jwt,
            @PathVariable long requestId,@PathVariable long fileId) {
        var file=service.download(id(jwt),requestId,fileId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(file.size()).cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options","nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment()
                        .filename(file.filename(),StandardCharsets.UTF_8).build().toString())
                .body(new FileSystemResource(file.path()));
    }

    @PostMapping("/{requestId}/approve")
    public ResponseEntity<ApiResponse<PrdReviewDto.Detail>> approve(@AuthenticationPrincipal Jwt jwt,
            @PathVariable long requestId,@RequestBody PrdReviewDto.Decision body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Da phe duyet tai san",service.approve(id(jwt),requestId,body)));
    }

    @PostMapping("/{requestId}/supplement")
    public ResponseEntity<ApiResponse<PrdReviewDto.Detail>> supplement(@AuthenticationPrincipal Jwt jwt,
            @PathVariable long requestId,@RequestBody PrdReviewDto.Reason body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Da yeu cau bo sung",service.supplement(id(jwt),requestId,body)));
    }

    @PostMapping("/{requestId}/reject")
    public ResponseEntity<ApiResponse<PrdReviewDto.Detail>> reject(@AuthenticationPrincipal Jwt jwt,
            @PathVariable long requestId,@RequestBody PrdReviewDto.Reason body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Da tu choi yeu cau",service.reject(id(jwt),requestId,body)));
    }
}
