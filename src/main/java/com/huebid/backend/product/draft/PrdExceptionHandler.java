package com.huebid.backend.product.draft;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.product.controller.SellerDraftController;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = SellerDraftController.class)
public class PrdExceptionHandler {
    @ExceptionHandler(PrdApiException.class)
    public ResponseEntity<ApiResponse<Void>> handle(PrdApiException ex) {
        return ResponseEntity.status(ex.status()).body(ApiResponse.error(ex.getMessage()));
    }
}
