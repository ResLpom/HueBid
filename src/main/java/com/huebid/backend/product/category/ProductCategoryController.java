package com.huebid.backend.product.category;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.huebid.backend.common.api.ApiResponse;

@RestController
@RequestMapping("/api/v1/product-categories")
@PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
public class ProductCategoryController {
    private final ProductCategoryRepository repository;

    public ProductCategoryController(ProductCategoryRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ProductCategoryOption>>> list() {
        return ResponseEntity.ok(ApiResponse.success(repository.findActiveOptions()));
    }
}
