package com.huebid.backend.product.controller;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.product.dto.ChiTietSanPhamCongKhaiDto;
import com.huebid.backend.product.dto.TrangSanPhamDto;
import com.huebid.backend.product.service.SanPhamCongKhaiService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public catalog: no authentication; read-only; private documents are never exposed. */
@RestController
@RequestMapping("/api/v1/products")
public class SanPhamCongKhaiController {
    private final SanPhamCongKhaiService service;

    public SanPhamCongKhaiController(SanPhamCongKhaiService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<TrangSanPhamDto>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return ResponseEntity.ok(ApiResponse.success(service.list(page, size)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ChiTietSanPhamCongKhaiDto>> detail(
            @PathVariable long id) {
        return ResponseEntity.ok(ApiResponse.success(service.detail(id)));
    }
}
