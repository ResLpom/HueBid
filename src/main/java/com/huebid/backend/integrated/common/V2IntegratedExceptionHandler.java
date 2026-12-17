package com.huebid.backend.integrated.common;

import com.huebid.backend.common.api.ApiResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/** Keep HTTP 400/403/404/409 from being masked by the legacy global catch-all. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages="com.huebid.backend.integrated")
public class V2IntegratedExceptionHandler {
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Void>> responseStatus(ResponseStatusException e){
        return ResponseEntity.status(e.getStatusCode()).body(ApiResponse.error(e.getReason()==null?"Request rejected":e.getReason()));
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> constraint(DataIntegrityViolationException e){
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error("Conflict or duplicate data (check unique/foreign-key constraints)"));
    }
}
