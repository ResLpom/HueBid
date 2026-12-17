package com.huebid.backend.account.dto;

import java.math.BigDecimal;

/** Diagnostic vendor response only. It does NOT authorize an eKYC state transition. */
public record EkycLivenessResultResponse(
        boolean nguoiThat,
        boolean khopKhuonMat,
        BigDecimal diemTuongDong,
        boolean canKiemTraThuCong,
        boolean datBuocKiemTraFpt,
        boolean duDieuKienGuiDuyet,
        String ketQua) { }
