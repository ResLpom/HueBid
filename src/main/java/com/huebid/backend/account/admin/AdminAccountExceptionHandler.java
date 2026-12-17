package com.huebid.backend.account.admin;

import com.huebid.backend.common.api.ApiResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/** Preserve explicit 400/403/404/409 account-admin responses instead of generic HTTP 500. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses=AdminAccountController.class)
public class AdminAccountExceptionHandler {
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Void>> status(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode())
            .body(ApiResponse.error(exception.getReason()==null?"Không thể xử lý tài khoản.":exception.getReason()));
    }
}
