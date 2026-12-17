package com.huebid.backend.account.dto;

import java.util.List;

public record ThongTinTaiKhoanResponse(
        Long maNguoiDung,
        String email,
        String soDienThoai,
        String hoTen,
        String diaChiGiaoHang,
        String tenNganHang,
        String soTaiKhoanNganHang,
        String tenChuTaiKhoan,
        String trangThaiTaiKhoan,
        List<String> vaiTro
) { }
