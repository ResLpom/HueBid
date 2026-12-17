package com.huebid.backend.account.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.huebid.backend.account.dto.DangNhapRequest;
import com.huebid.backend.account.dto.DangNhapResponse;
import com.huebid.backend.account.service.DangNhapService;

@RestController
@RequestMapping("/api/v1/auth")
public class DangNhapController {
    private final DangNhapService dangNhapService;

    public DangNhapController(DangNhapService dangNhapService) {
        this.dangNhapService = dangNhapService;
    }

    @PostMapping("/login")
    public ResponseEntity<DangNhapResponse> dangNhap(@Valid @RequestBody DangNhapRequest request) {
        return ResponseEntity.ok(dangNhapService.dangNhap(request));
    }
}
