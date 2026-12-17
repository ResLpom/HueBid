package com.huebid.backend.account.controller;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.huebid.backend.account.dto.DangKyTaiKhoanRequest;
import com.huebid.backend.account.dto.DangKyTaiKhoanResponse;
import com.huebid.backend.account.service.TaiKhoanService;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final TaiKhoanService taiKhoanService;

    public AuthController(
            TaiKhoanService taiKhoanService
    ) {
        this.taiKhoanService = taiKhoanService;
    }

    @PostMapping("/register")
    public ResponseEntity<DangKyTaiKhoanResponse> dangKy(
            @Valid
            @RequestBody DangKyTaiKhoanRequest request
    ) {

        DangKyTaiKhoanResponse response =
                taiKhoanService.dangKy(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }
}