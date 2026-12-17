package com.huebid.backend.account.entity;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "NGUOIDUNG")
public class NguoiDung {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "MaNguoiDung")
    private Long maNguoiDung;

    @Column(name = "TenDangNhap", length = 50)
    private String tenDangNhap;

    @Column(name = "MatKhauMaHoa", nullable = false, length = 100)
    private String matKhauMaHoa;

    @Column(name = "PhienBanMatKhau", nullable = false)
    private Integer phienBanMatKhau;


    @Column(name = "SoDienThoai", length = 20)
    private String soDienThoai;

    @Column(name = "Email", length = 255)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "TrangThaiTaiKhoan", nullable = false, length = 30)
    private TrangThaiTaiKhoan trangThaiTaiKhoan;

    @Column(name = "SoLanDangNhapSai", nullable = false)
    private Integer soLanDangNhapSai;

    @Column(name = "KhoaDangNhapDen")
    private LocalDateTime khoaDangNhapDen;

    @Column(name = "DangNhapGanNhatLuc")
    private LocalDateTime dangNhapGanNhatLuc;

    @Column(name = "TaoLuc", nullable = false, updatable = false)
    private LocalDateTime taoLuc;

    @Column(name = "CapNhatLuc", nullable = false)
    private LocalDateTime capNhatLuc;

    public NguoiDung() {
    }

    @PrePersist
    public void prePersist() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        if (trangThaiTaiKhoan == null) {
            trangThaiTaiKhoan = TrangThaiTaiKhoan.UNVERIFIED;
        }

        if (phienBanMatKhau == null) phienBanMatKhau = 0;

        if (soLanDangNhapSai == null) {
            soLanDangNhapSai = 0;
        }

        if (taoLuc == null) {
            taoLuc = now;
        }

        capNhatLuc = now;
    }

    @PreUpdate
    public void preUpdate() {
        capNhatLuc = LocalDateTime.now(ZoneOffset.UTC);
    }

    public Long getMaNguoiDung() {
        return maNguoiDung;
    }

    public void setMaNguoiDung(Long maNguoiDung) {
        this.maNguoiDung = maNguoiDung;
    }

    public String getTenDangNhap() {
        return tenDangNhap;
    }

    public void setTenDangNhap(String tenDangNhap) {
        this.tenDangNhap = tenDangNhap;
    }

    public String getMatKhauMaHoa() {
        return matKhauMaHoa;
    }

    public void setMatKhauMaHoa(String matKhauMaHoa) {
        this.matKhauMaHoa = matKhauMaHoa;
    }

    public Integer getPhienBanMatKhau() { return phienBanMatKhau == null ? 0 : phienBanMatKhau; }
    public void setPhienBanMatKhau(Integer version) { this.phienBanMatKhau = version; }

    public String getSoDienThoai() {
        return soDienThoai;
    }

    public void setSoDienThoai(String soDienThoai) {
        this.soDienThoai = soDienThoai;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public TrangThaiTaiKhoan getTrangThaiTaiKhoan() {
        return trangThaiTaiKhoan;
    }

    public void setTrangThaiTaiKhoan(
            TrangThaiTaiKhoan trangThaiTaiKhoan
    ) {
        this.trangThaiTaiKhoan = trangThaiTaiKhoan;
    }

    public Integer getSoLanDangNhapSai() {
        return soLanDangNhapSai;
    }

    public void setSoLanDangNhapSai(Integer soLanDangNhapSai) {
        this.soLanDangNhapSai = soLanDangNhapSai;
    }

    public LocalDateTime getKhoaDangNhapDen() {
        return khoaDangNhapDen;
    }

    public void setKhoaDangNhapDen(LocalDateTime khoaDangNhapDen) {
        this.khoaDangNhapDen = khoaDangNhapDen;
    }

    public LocalDateTime getDangNhapGanNhatLuc() {
        return dangNhapGanNhatLuc;
    }

    public void setDangNhapGanNhatLuc(
            LocalDateTime dangNhapGanNhatLuc
    ) {
        this.dangNhapGanNhatLuc = dangNhapGanNhatLuc;
    }

    public LocalDateTime getTaoLuc() {
        return taoLuc;
    }

    public void setTaoLuc(LocalDateTime taoLuc) {
        this.taoLuc = taoLuc;
    }

    public LocalDateTime getCapNhatLuc() {
        return capNhatLuc;
    }

    public void setCapNhatLuc(LocalDateTime capNhatLuc) {
        this.capNhatLuc = capNhatLuc;
    }
}
