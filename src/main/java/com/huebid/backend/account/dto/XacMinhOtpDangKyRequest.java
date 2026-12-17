package com.huebid.backend.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record XacMinhOtpDangKyRequest(

        @NotNull
        Long maNguoiDung,

        @NotBlank
        @Pattern(
                regexp = "^\\d{6}$",
                message = "OTP phải gồm đúng 6 chữ số"
        )
        String maOtp

) {
}