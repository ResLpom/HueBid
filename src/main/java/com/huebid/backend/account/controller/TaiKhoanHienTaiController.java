package com.huebid.backend.account.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import com.huebid.backend.account.dto.CapNhatHoSoRequest;
import com.huebid.backend.account.dto.GuiOtpThayDoiSoDienThoaiRequest;
import com.huebid.backend.account.dto.OtpResponse;
import com.huebid.backend.account.dto.ThongTinTaiKhoanResponse;
import com.huebid.backend.account.dto.XacMinhOtpThayDoiSoDienThoaiRequest;
import com.huebid.backend.account.service.AccountProfileService;
import com.huebid.backend.account.service.DangNhapService;
import com.huebid.backend.common.api.ApiResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/account")
@Validated
public class TaiKhoanHienTaiController {
    private final DangNhapService dangNhapService;
    private final AccountProfileService profileService;

    public TaiKhoanHienTaiController(DangNhapService dangNhapService, AccountProfileService profileService) {
        this.dangNhapService = dangNhapService;
        this.profileService = profileService;
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<ThongTinTaiKhoanResponse>> me(@AuthenticationPrincipal Jwt jwt) {
        Long id = Long.valueOf(jwt.getSubject());
        return ResponseEntity.ok(ApiResponse.success(dangNhapService.thongTinTaiKhoan(id)));
    }

    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<Void>> updateProfile(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CapNhatHoSoRequest request) {
        profileService.updateProfile(Long.valueOf(jwt.getSubject()), request);
        return ResponseEntity.ok(ApiResponse.success("Đã lưu thông tin hồ sơ cá nhân."));
    }

    @PostMapping("/profile/phone-change/send")
    public ResponseEntity<ApiResponse<OtpResponse>> sendPhoneChangeOtp(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GuiOtpThayDoiSoDienThoaiRequest request) {
        OtpResponse response = profileService.sendPhoneChangeOtp(Long.valueOf(jwt.getSubject()), request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/profile/phone-change/verify")
    public ResponseEntity<ApiResponse<Void>> verifyPhoneChangeOtp(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody XacMinhOtpThayDoiSoDienThoaiRequest request) {
        profileService.verifyPhoneChangeOtp(Long.valueOf(jwt.getSubject()), request);
        return ResponseEntity.ok(ApiResponse.success("Đã xác minh và cập nhật số điện thoại."));
    }
}
