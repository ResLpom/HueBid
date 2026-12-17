package com.huebid.backend.account.exception;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.huebid.backend.common.api.ApiResponse;

/** Handles login errors before GlobalExceptionHandler's generic 500 handler. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class DangNhapExceptionHandler {

    @ExceptionHandler(LoginException.class)
    public ResponseEntity<ApiResponse<Void>> handleLogin(LoginException ex) {
        return ResponseEntity.status(ex.getHttpStatus())
                .body(ApiResponse.error(ex.getMessage()));
    }
}
