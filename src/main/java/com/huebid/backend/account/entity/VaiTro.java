package com.huebid.backend.account.entity;

import jakarta.persistence.*;


@Entity
@Table(name = "VAITRO")
public class VaiTro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "MaVaiTro")
    private Short maVaiTro;

    @Column(
            name = "TenVaiTro",
            nullable = false,
            unique = true,
            length = 20
    )
    private String tenVaiTro;

    @Column(
            name = "MoTa",
            length = 255
    )
    private String moTa;

    @Column(
            name = "DangHoatDong",
            nullable = false
    )
    private Boolean dangHoatDong;

    @PrePersist
    public void prePersist() {

        if (dangHoatDong == null) {
            dangHoatDong = true;
        }
    }

    public VaiTro() {}
    public VaiTro(Short maVaiTro, String tenVaiTro, String moTa, Boolean dangHoatDong) {
        this.maVaiTro = maVaiTro;
        this.tenVaiTro = tenVaiTro;
        this.moTa = moTa;
        this.dangHoatDong = dangHoatDong;
    }
    public Short getMaVaiTro() { return this.maVaiTro; }
    public void setMaVaiTro(Short value) { this.maVaiTro = value; }
    public String getTenVaiTro() { return this.tenVaiTro; }
    public void setTenVaiTro(String value) { this.tenVaiTro = value; }
    public String getMoTa() { return this.moTa; }
    public void setMoTa(String value) { this.moTa = value; }
    public Boolean getDangHoatDong() { return this.dangHoatDong; }
    public void setDangHoatDong(Boolean value) { this.dangHoatDong = value; }
    public static Builder builder() { return new Builder(); }
    public static final class Builder {
        private Short maVaiTro;
        private String tenVaiTro;
        private String moTa;
        private Boolean dangHoatDong;
        public Builder maVaiTro(Short value) { this.maVaiTro = value; return this; }
        public Builder tenVaiTro(String value) { this.tenVaiTro = value; return this; }
        public Builder moTa(String value) { this.moTa = value; return this; }
        public Builder dangHoatDong(Boolean value) { this.dangHoatDong = value; return this; }
        public VaiTro build() {
            return new VaiTro(maVaiTro, tenVaiTro, moTa, dangHoatDong);
        }
    }
}
