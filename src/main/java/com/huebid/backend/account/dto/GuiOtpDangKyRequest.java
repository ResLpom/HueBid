package com.huebid.backend.account.dto;

import com.huebid.backend.account.entity.KenhGuiOtp;

import jakarta.validation.constraints.NotNull;

public record GuiOtpDangKyRequest(

        @NotNull
        Long maNguoiDung,

        @NotNull
        KenhGuiOtp kenhGui

) {
}