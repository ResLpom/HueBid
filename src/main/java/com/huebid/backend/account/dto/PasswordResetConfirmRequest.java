package com.huebid.backend.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.huebid.backend.account.entity.KenhGuiOtp;

public record PasswordResetConfirmRequest(
    @NotBlank @Size(max=255) String emailHoacSoDienThoai,
    KenhGuiOtp kenhGui,
    @NotBlank @Pattern(regexp="^[0-9]{6}$",message="OTP phải gồm 6 chữ số") String maOtp,
    @NotBlank @Size(min=8,max=100)
    @Pattern(regexp="^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,100}$",
             message="Mật khẩu cần ít nhất 8 ký tự, có chữ hoa, chữ thường và chữ số") String matKhauMoi,
    @NotBlank String nhapLaiMatKhau
) { }
