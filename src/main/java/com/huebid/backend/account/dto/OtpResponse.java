package com.huebid.backend.account.dto;

import java.time.LocalDateTime;

public record OtpResponse(

        String message,
        LocalDateTime expiresAt

) {
}