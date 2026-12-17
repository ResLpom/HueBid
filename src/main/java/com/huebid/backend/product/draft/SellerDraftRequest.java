package com.huebid.backend.product.draft;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Draft input: seller ID is intentionally absent (taken only from JWT). */
public record SellerDraftRequest(
        Long maDanhMuc,
        String tenTaiSan,
        String moTa,
        String tinhTrangTaiSan,
        String xuatXu,
        String diaDiemTaiSan,
        String ghiChuSoHuu,
        BigDecimal giaKhoiDiem,
        BigDecimal giaDuTru,
        BigDecimal buocGia,
        BigDecimal tienCocDeXuat,
        LocalDateTime thoiGianBatDauDeXuat,
        LocalDateTime thoiGianKetThucDeXuat
) { }
