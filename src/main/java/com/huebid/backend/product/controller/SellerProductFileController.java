package com.huebid.backend.product.controller;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.product.media.SellerProductFileDto;
import com.huebid.backend.product.media.SellerProductFileService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/v1/seller/products/{assetId}/files")
public class SellerProductFileController {
    private final SellerProductFileService service;
    public SellerProductFileController(SellerProductFileService service) { this.service = service; }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<SellerProductFileDto>> upload(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long assetId,
            @RequestParam("type") String type,
            @RequestParam(value = "displayOrder", defaultValue = "0") int displayOrder,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Da tai file; chua cong khai",
                        service.upload(userId(jwt), assetId, type, displayOrder, file)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<SellerProductFileDto>>> list(
            @AuthenticationPrincipal Jwt jwt, @PathVariable long assetId) {
        return ResponseEntity.ok(ApiResponse.success(service.list(userId(jwt), assetId)));
    }

    @GetMapping("/{fileId}/download")
    public ResponseEntity<Resource> download(
            @AuthenticationPrincipal Jwt jwt, @PathVariable long assetId,
            @PathVariable long fileId) {
        var download = service.download(userId(jwt), assetId, fileId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(download.size())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(download.downloadName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(new FileSystemResource(download.path()));
    }

    @DeleteMapping("/{fileId}")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal Jwt jwt, @PathVariable long assetId,
            @PathVariable long fileId) {
        service.delete(userId(jwt), assetId, fileId);
        return ResponseEntity.ok(ApiResponse.success("Da xoa metadata file va len lich xoa ban luu tru"));
    }

    private static long userId(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }
}
