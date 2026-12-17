package com.huebid.backend.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DangNhapRequest(
        @NotBlank(message = "Vui lòng nhập Email hoặc số điện thoại")
        @Size(max = 255, message = "Thông tin đăng nhập quá dài")
        String emailHoacSoDienThoai,

        @NotBlank(message = "Vui lòng nhập mật khẩu")
        String matKhau,

        boolean ghiNhoDangNhap
) {
    // Backward compatibility for existing tests/callers that do not request persistence.
    public DangNhapRequest(String emailHoacSoDienThoai, String matKhau) {
        this(emailHoacSoDienThoai, matKhau, false);
    }
}
