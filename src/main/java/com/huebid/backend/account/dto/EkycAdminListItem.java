package com.huebid.backend.account.dto;
import java.time.LocalDateTime;

/** No raw CCCD, private file keys or photos in queue response. */
public record EkycAdminListItem(Long maEkyc, Long maNguoiDung, String trangThai,
                                boolean daDuHaiMat, boolean coAnhKhuonMat,
                                LocalDateTime ngayTao) { }
