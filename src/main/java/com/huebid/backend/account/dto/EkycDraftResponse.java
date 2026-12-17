package com.huebid.backend.account.dto;

/** Never expose private image paths, raw CCCD values or document bytes in API responses. */
public record EkycDraftResponse(
        Long maEkyc,
        String trangThai,
        boolean daTaiMatTruoc,
        boolean daTaiMatSau,
        boolean daXacMinhKhuonMat,
        boolean duDieuKienGuiDuyet
) { }
