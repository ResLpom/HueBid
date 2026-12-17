package com.huebid.backend.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.huebid.backend.account.entity.KenhGuiOtp;

public record PasswordResetSendRequest(
    @NotBlank @Size(max=255) String emailHoacSoDienThoai,
    KenhGuiOtp kenhGui
) { }
