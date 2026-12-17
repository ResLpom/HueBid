package com.huebid.backend.product.draft;

import java.util.List;

public record SellerDraftPage(
        List<SellerDraftResponse> content,
        int page,
        int size,
        long totalElements,
        long totalPages,
        boolean empty
) { }
