package com.huebid.backend.product.dto;

import java.math.BigDecimal;

public record SanPhamCongKhaiDto(
        Long maTaiSan,
        String tenTaiSan,
        Long maDanhMuc,
        String tenDanhMuc,
        String tinhTrangTaiSan,
        BigDecimal giaKhoiDiem,
        Long maTepDaiDien
) {}
