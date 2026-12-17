package com.huebid.backend.product.dto;

import java.math.BigDecimal;
import java.util.List;

/** Do not add GhiChuSoHuu, KhoaLuuTru, original documentation URLs here. */
public record ChiTietSanPhamCongKhaiDto(
        Long maTaiSan,
        String tenTaiSan,
        Long maDanhMuc,
        String tenDanhMuc,
        String moTa,
        String tinhTrangTaiSan,
        String xuatXu,
        String diaDiemTaiSan,
        BigDecimal giaKhoiDiem,
        BigDecimal buocGia,
        List<TepCongKhaiDto> tepCongKhai
) {}
