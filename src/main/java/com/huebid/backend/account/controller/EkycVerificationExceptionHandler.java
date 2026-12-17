package com.huebid.backend.account.controller;

import com.huebid.backend.account.ekyc.EkycProviderUnavailableException;
import com.huebid.backend.common.api.ApiResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class EkycVerificationExceptionHandler {
    @ExceptionHandler(EkycProviderUnavailableException.class)
    public ResponseEntity<ApiResponse<Void>> unavailable(EkycProviderUnavailableException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.error(exception.getMessage()));
    }
}
