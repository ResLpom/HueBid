package com.huebid.backend.product.draft;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Stateless, dependency-free business validation for PRD-UC03 draft only. */
public final class SellerDraftRules {
    private SellerDraftRules() { }

    public static void validate(SellerDraftRequest request) {
        if (request == null) throw new IllegalArgumentException("Thieu du lieu tai san");
        if (request.maDanhMuc() == null || request.maDanhMuc() <= 0) {
            throw new IllegalArgumentException("Ma danh muc khong hop le");
        }
        boundedRequired("Ten tai san", request.tenTaiSan(), 255);
        boundedOptional("Mo ta", request.moTa(), 100000);
        boundedOptional("Tinh trang tai san", request.tinhTrangTaiSan(), 500);
        boundedOptional("Xuat xu", request.xuatXu(), 255);
        boundedOptional("Dia diem", request.diaDiemTaiSan(), 500);
        boundedOptional("Ghi chu so huu", request.ghiChuSoHuu(), 1000);

        positiveWhenPresent("Gia khoi diem", request.giaKhoiDiem());
        positiveWhenPresent("Gia du tru", request.giaDuTru());
        positiveWhenPresent("Buoc gia", request.buocGia());
        positiveWhenPresent("Tien coc de xuat", request.tienCocDeXuat());
        if (request.giaKhoiDiem() != null && request.giaDuTru() != null
                && request.giaDuTru().compareTo(request.giaKhoiDiem()) < 0) {
            throw new IllegalArgumentException("Gia du tru phai >= gia khoi diem");
        }
        LocalDateTime start = request.thoiGianBatDauDeXuat();
        LocalDateTime end = request.thoiGianKetThucDeXuat();
        if (start != null && end != null && !end.isAfter(start)) {
            throw new IllegalArgumentException("Thoi gian ket thuc phai sau thoi gian bat dau");
        }
    }

    private static void boundedRequired(String name, String value, int limit) {
        if (value == null || value.isBlank() || value.length() > limit) {
            throw new IllegalArgumentException(name + " bat buoc va khong qua " + limit + " ky tu");
        }
    }
    private static void boundedOptional(String name, String value, int limit) {
        if (value != null && value.length() > limit) {
            throw new IllegalArgumentException(name + " khong qua " + limit + " ky tu");
        }
    }
    private static void positiveWhenPresent(String name, BigDecimal value) {
        if (value == null) return;
        if (value.stripTrailingZeros().scale() > 0 || value.signum() <= 0
                || value.compareTo(new BigDecimal("9999999999999999999")) > 0) {
            throw new IllegalArgumentException(name + " phai la so nguyen duong toi da 19 chu so");
        }
    }
}
