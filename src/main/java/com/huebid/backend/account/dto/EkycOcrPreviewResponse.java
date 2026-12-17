package com.huebid.backend.account.dto;

import java.time.LocalDate;

/** Sensitive information returned only to the authenticated owner. Never cache. */
public record EkycOcrPreviewResponse(String soCccd, String hoTen, LocalDate ngaySinh,
                                     boolean duocXacNhanTuDichVuOcr) { }
