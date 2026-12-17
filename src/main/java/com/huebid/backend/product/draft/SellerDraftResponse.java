package com.huebid.backend.product.draft;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Private response for owner only. Contains no raw document storage keys. */
public record SellerDraftResponse(
        Long maTaiSan,
        String maTaiSanHienThi,
        Long maYeuCau,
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
        LocalDateTime thoiGianKetThucDeXuat,
        String trangThaiYeuCau,
        Boolean congKhai,
        LocalDateTime taoLuc,
        LocalDateTime capNhatLuc
) { }
