package com.huebid.backend.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record GuiOtpThayDoiSoDienThoaiRequest(
        @NotBlank(message = "Vui lòng nhập số điện thoại mới")
        @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0")
        String soDienThoai
) { }
