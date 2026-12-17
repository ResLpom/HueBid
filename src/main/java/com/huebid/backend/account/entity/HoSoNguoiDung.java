package com.huebid.backend.account.entity;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;


@Entity
@Table(name = "HOSONGUOIDUNG")
public class HoSoNguoiDung {

    @Id
    @Column(name = "MaNguoiDung")
    private Long maNguoiDung;

    @Column(
            name = "HoTen",
            nullable = false,
            length = 150
    )
    private String hoTen;

    @Column(
            name = "AnhDaiDien",
            length = 500
    )
    private String anhDaiDien;

    @Column(
            name = "DiaChiGiaoHang",
            length = 500
    )
    private String diaChiGiaoHang;

    @Column(
            name = "TenNganHang",
            length = 150
    )
    private String tenNganHang;

    @Column(
            name = "SoTaiKhoanNganHang",
            length = 50
    )
    private String soTaiKhoanNganHang;

    @Column(
            name = "TenChuTaiKhoan",
            length = 150
    )
    private String tenChuTaiKhoan;

    @Column(
            name = "NgayCapNhat",
            nullable = false
    )
    private LocalDateTime ngayCapNhat;

    @PrePersist
    @PreUpdate
    public void capNhatThoiGian() {
        ngayCapNhat = LocalDateTime.now(ZoneOffset.UTC);
    }

    public HoSoNguoiDung() {}
    public HoSoNguoiDung(Long maNguoiDung, String hoTen, String anhDaiDien, String diaChiGiaoHang, String tenNganHang, String soTaiKhoanNganHang, String tenChuTaiKhoan, LocalDateTime ngayCapNhat) {
        this.maNguoiDung = maNguoiDung;
        this.hoTen = hoTen;
        this.anhDaiDien = anhDaiDien;
        this.diaChiGiaoHang = diaChiGiaoHang;
        this.tenNganHang = tenNganHang;
        this.soTaiKhoanNganHang = soTaiKhoanNganHang;
        this.tenChuTaiKhoan = tenChuTaiKhoan;
        this.ngayCapNhat = ngayCapNhat;
    }
    public Long getMaNguoiDung() { return this.maNguoiDung; }
    public void setMaNguoiDung(Long value) { this.maNguoiDung = value; }
    public String getHoTen() { return this.hoTen; }
    public void setHoTen(String value) { this.hoTen = value; }
    public String getAnhDaiDien() { return this.anhDaiDien; }
    public void setAnhDaiDien(String value) { this.anhDaiDien = value; }
    public String getDiaChiGiaoHang() { return this.diaChiGiaoHang; }
    public void setDiaChiGiaoHang(String value) { this.diaChiGiaoHang = value; }
    public String getTenNganHang() { return this.tenNganHang; }
    public void setTenNganHang(String value) { this.tenNganHang = value; }
    public String getSoTaiKhoanNganHang() { return this.soTaiKhoanNganHang; }
    public void setSoTaiKhoanNganHang(String value) { this.soTaiKhoanNganHang = value; }
    public String getTenChuTaiKhoan() { return this.tenChuTaiKhoan; }
    public void setTenChuTaiKhoan(String value) { this.tenChuTaiKhoan = value; }
    public LocalDateTime getNgayCapNhat() { return this.ngayCapNhat; }
    public void setNgayCapNhat(LocalDateTime value) { this.ngayCapNhat = value; }
    public static Builder builder() { return new Builder(); }
    public static final class Builder {
        private Long maNguoiDung;
        private String hoTen;
        private String anhDaiDien;
        private String diaChiGiaoHang;
        private String tenNganHang;
        private String soTaiKhoanNganHang;
        private String tenChuTaiKhoan;
        private LocalDateTime ngayCapNhat;
        public Builder maNguoiDung(Long value) { this.maNguoiDung = value; return this; }
        public Builder hoTen(String value) { this.hoTen = value; return this; }
        public Builder anhDaiDien(String value) { this.anhDaiDien = value; return this; }
        public Builder diaChiGiaoHang(String value) { this.diaChiGiaoHang = value; return this; }
        public Builder tenNganHang(String value) { this.tenNganHang = value; return this; }
        public Builder soTaiKhoanNganHang(String value) { this.soTaiKhoanNganHang = value; return this; }
        public Builder tenChuTaiKhoan(String value) { this.tenChuTaiKhoan = value; return this; }
        public Builder ngayCapNhat(LocalDateTime value) { this.ngayCapNhat = value; return this; }
        public HoSoNguoiDung build() {
            return new HoSoNguoiDung(maNguoiDung, hoTen, anhDaiDien, diaChiGiaoHang, tenNganHang, soTaiKhoanNganHang, tenChuTaiKhoan, ngayCapNhat);
        }
    }
}
