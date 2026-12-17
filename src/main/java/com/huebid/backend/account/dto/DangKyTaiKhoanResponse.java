package com.huebid.backend.account.dto;

public class DangKyTaiKhoanResponse {

    private Long maNguoiDung;
    private String email;
    private String soDienThoai;
    private String trangThai;

    public DangKyTaiKhoanResponse() {
    }

    public DangKyTaiKhoanResponse(
            Long maNguoiDung,
            String email,
            String soDienThoai,
            String trangThai
    ) {
        this.maNguoiDung = maNguoiDung;
        this.email = email;
        this.soDienThoai = soDienThoai;
        this.trangThai = trangThai;
    }

    public Long getMaNguoiDung() {
        return maNguoiDung;
    }

    public String getEmail() {
        return email;
    }

    public String getSoDienThoai() {
        return soDienThoai;
    }

    public String getTrangThai() {
        return trangThai;
    }
}
