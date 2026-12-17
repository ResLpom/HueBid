package com.huebid.backend.product.media;

import java.time.LocalDateTime;

/** Public metadata for the authenticated owner. Never includes KhoaLuuTru. */
public record SellerProductFileDto(
        long maTepTaiSan,
        long maTaiSan,
        String loaiTep,
        String tenTepGoc,
        String loaiMime,
        long dungLuongByte,
        boolean congKhai,
        int thuTuHienThi,
        LocalDateTime taiLenLuc
) {}
