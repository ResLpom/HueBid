package com.huebid.backend.account.dto;

import java.util.List;

public record DangNhapResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        Long maNguoiDung,
        String trangThaiTaiKhoan,
        List<String> vaiTro
) { }
