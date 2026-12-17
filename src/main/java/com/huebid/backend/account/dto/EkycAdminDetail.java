package com.huebid.backend.account.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Only ADMIN can request this sensitive detail. Media is served by a separate guarded endpoint. */
public record EkycAdminDetail(Long maEkyc, Long maNguoiDung, String trangThai,
                              String soCccd, BigDecimal diemKhopKhuonMat,
                              boolean daTaiMatTruoc, boolean daTaiMatSau,
                              boolean coAnhLive, String lyDoTuChoi,
                              Long maAdminKiemDuyet, LocalDateTime ngayKiemDuyet,
                              LocalDateTime ngayTao) { }
