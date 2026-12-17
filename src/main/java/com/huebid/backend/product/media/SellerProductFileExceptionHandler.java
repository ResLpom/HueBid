package com.huebid.backend.product.media;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.product.controller.SellerProductFileController;
import com.huebid.backend.product.draft.PrdApiException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.multipart.MultipartException;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = SellerProductFileController.class)
public class SellerProductFileExceptionHandler {
    @ExceptionHandler(PrdApiException.class)
    public ResponseEntity<ApiResponse<Void>> handlePrd(PrdApiException ex) {
        return ResponseEntity.status(ex.status()).body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleTooLarge(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(ApiResponse.error("File vuot gioi han multipart"));
    }

    @ExceptionHandler({ MissingServletRequestPartException.class,
            MissingServletRequestParameterException.class, MultipartException.class })
    public ResponseEntity<ApiResponse<Void>> handleMultipart(Exception ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error("Yeu cau upload thieu type/file hoac sai form-data"));
    }
}
