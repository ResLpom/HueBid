package com.huebid.backend.product.category;

/** Human-readable category option. Internal IDs are sent only as form values. */
public record ProductCategoryOption(
        Long maDanhMuc,
        Long maDanhMucCha,
        String tenDanhMuc,
        String tenDayDu,
        String maTienTo
) { }
