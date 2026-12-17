package com.huebid.backend.account.dto;

import jakarta.validation.constraints.Size;

public record CapNhatHoSoRequest(
        @Size(max = 150, message = "Họ tên không được vượt quá 150 ký tự")
        String hoTen,
        @Size(max = 500, message = "Địa chỉ không được vượt quá 500 ký tự")
        String diaChiGiaoHang,
        @Size(max = 150, message = "Tên ngân hàng tối đa 150 ký tự") String tenNganHang,
        @Size(max = 50, message = "Số tài khoản ngân hàng tối đa 50 ký tự") String soTaiKhoanNganHang,
        @Size(max = 150, message = "Tên chủ tài khoản tối đa 150 ký tự") String tenChuTaiKhoan
) { }
