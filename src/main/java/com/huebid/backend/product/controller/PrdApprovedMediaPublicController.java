package com.huebid.backend.product.controller;

import com.huebid.backend.product.review.PrdPublicMediaService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/products")
public class PrdApprovedMediaPublicController {
    private final PrdPublicMediaService service;
    public PrdApprovedMediaPublicController(PrdPublicMediaService service) { this.service=service; }

    @GetMapping("/{assetId}/files/{fileId}")
    public ResponseEntity<Resource> media(@PathVariable long assetId,@PathVariable long fileId) {
        var file=service.file(assetId,fileId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mime()))
                .contentLength(file.size())
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options","nosniff")
                .header("Content-Security-Policy","default-src 'none'; sandbox")
                .body(new FileSystemResource(file.path()));
    }
}
