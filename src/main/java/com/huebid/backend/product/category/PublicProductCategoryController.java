package com.huebid.backend.product.category;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.huebid.backend.common.api.ApiResponse;

/**
 * Public read-only category list used by product search.
 * It deliberately reuses the exact repository and category IDs used by seller draft creation.
 */
@RestController
@RequestMapping("/api/v1/product-categories/public")
public class PublicProductCategoryController {
    private final ProductCategoryRepository repository;

    public PublicProductCategoryController(ProductCategoryRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ProductCategoryOption>>> list() {
        return ResponseEntity.ok(ApiResponse.success(repository.findActiveOptions()));
    }
}
