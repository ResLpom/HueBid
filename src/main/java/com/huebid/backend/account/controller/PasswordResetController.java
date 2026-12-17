package com.huebid.backend.account.controller;

import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.huebid.backend.account.dto.PasswordResetSendRequest;
import com.huebid.backend.account.dto.PasswordResetConfirmRequest;
import com.huebid.backend.account.service.PasswordResetService;
import com.huebid.backend.common.api.ApiResponse;

/** Public endpoints; use OTP challenge, never the user's current password. */
@RestController
@RequestMapping("/api/v1/auth/password-reset")
public class PasswordResetController {
    private final PasswordResetService reset;
    public PasswordResetController(PasswordResetService reset){this.reset=reset;}

    @GetMapping("/capabilities")
    public ResponseEntity<ApiResponse<Map<String,Boolean>>> capabilities(){
        return ResponseEntity.ok(ApiResponse.success(reset.capabilities()));
    }

    @PostMapping("/send")
    public ResponseEntity<ApiResponse<Void>> send(@Valid @RequestBody PasswordResetSendRequest body){
        return ResponseEntity.ok(ApiResponse.success(reset.request(body)));
    }

    @PostMapping("/confirm")
    public ResponseEntity<ApiResponse<Void>> confirm(@Valid @RequestBody PasswordResetConfirmRequest body){
        reset.confirm(body);
        return ResponseEntity.ok(ApiResponse.success("Đổi mật khẩu thành công. Vui lòng đăng nhập lại."));
    }
}
