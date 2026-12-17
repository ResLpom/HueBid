package com.huebid.backend.product.controller;

import com.huebid.backend.product.draft.PrdApiException;
import com.huebid.backend.common.api.ApiResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes=PrdApprovedMediaPublicController.class)
public class PrdPublicMediaExceptionHandler {
    @ExceptionHandler(PrdApiException.class)
    public ResponseEntity<ApiResponse<Void>> handle(PrdApiException ex) {
        return ResponseEntity.status(ex.status()).body(ApiResponse.error(ex.getMessage()));
    }
}
