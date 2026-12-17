package com.huebid.backend.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record XacMinhOtpThayDoiSoDienThoaiRequest(
        @NotBlank(message = "Vui lòng nhập số điện thoại mới")
        @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0")
        String soDienThoai,
        @NotBlank(message = "Vui lòng nhập mã OTP")
        @Pattern(regexp = "^\\d{6}$", message = "OTP phải gồm đúng 6 chữ số")
        String maOtp
) { }
