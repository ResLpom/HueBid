package com.huebid.backend.product.dto;

import java.util.List;

public record TrangSanPhamDto(
        List<SanPhamCongKhaiDto> content,
        int page,
        int size,
        long totalElements,
        long totalPages,
        boolean empty
) {}
