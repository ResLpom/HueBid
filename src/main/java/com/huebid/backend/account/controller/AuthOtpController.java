package com.huebid.backend.account.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import com.huebid.backend.account.dto.GuiOtpDangKyRequest;
import com.huebid.backend.account.dto.OtpResponse;
import com.huebid.backend.account.dto.XacMinhOtpDangKyRequest;
import com.huebid.backend.account.service.OtpService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/auth/otp")
@Validated
public class AuthOtpController {

    private final OtpService otpService;

    public AuthOtpController(
            OtpService otpService
    ) {
        this.otpService = otpService;
    }

    @PostMapping("/registration/send")
    public ResponseEntity<OtpResponse>
    guiOtpDangKy(
            @Valid
            @RequestBody
            GuiOtpDangKyRequest request
    ) {

        return ResponseEntity.ok(
                otpService.guiOtpDangKy(request)
        );
    }

    @PostMapping("/registration/verify")
    public ResponseEntity<Void>
    xacMinhOtpDangKy(
            @Valid
            @RequestBody
            XacMinhOtpDangKyRequest request
    ) {

        otpService.xacMinhOtpDangKy(
                request
        );

        return ResponseEntity.noContent().build();
    }
}