package com.huebid.backend.account.entity;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import jakarta.persistence.*;


@Entity
@Table(name = "VAITRONGUOIDUNG")
@IdClass(VaiTroNguoiDungId.class)
public class VaiTroNguoiDung {

    @Id
    @Column(name = "MaNguoiDung")
    private Long maNguoiDung;

    @Id
    @Column(name = "MaVaiTro")
    private Short maVaiTro;

    @Column(name = "MaNguoiGan")
    private Long maNguoiGan;

    @Column(
            name = "NgayGan",
            nullable = false
    )
    private LocalDateTime ngayGan;

    @PrePersist
    public void prePersist() {

        if (ngayGan == null) {
            ngayGan =
                    LocalDateTime.now(ZoneOffset.UTC);
        }
    }

    public VaiTroNguoiDung() {}
    public VaiTroNguoiDung(Long maNguoiDung, Short maVaiTro, Long maNguoiGan, LocalDateTime ngayGan) {
        this.maNguoiDung = maNguoiDung;
        this.maVaiTro = maVaiTro;
        this.maNguoiGan = maNguoiGan;
        this.ngayGan = ngayGan;
    }
    public Long getMaNguoiDung() { return this.maNguoiDung; }
    public void setMaNguoiDung(Long value) { this.maNguoiDung = value; }
    public Short getMaVaiTro() { return this.maVaiTro; }
    public void setMaVaiTro(Short value) { this.maVaiTro = value; }
    public Long getMaNguoiGan() { return this.maNguoiGan; }
    public void setMaNguoiGan(Long value) { this.maNguoiGan = value; }
    public LocalDateTime getNgayGan() { return this.ngayGan; }
    public void setNgayGan(LocalDateTime value) { this.ngayGan = value; }
    public static Builder builder() { return new Builder(); }
    public static final class Builder {
        private Long maNguoiDung;
        private Short maVaiTro;
        private Long maNguoiGan;
        private LocalDateTime ngayGan;
        public Builder maNguoiDung(Long value) { this.maNguoiDung = value; return this; }
        public Builder maVaiTro(Short value) { this.maVaiTro = value; return this; }
        public Builder maNguoiGan(Long value) { this.maNguoiGan = value; return this; }
        public Builder ngayGan(LocalDateTime value) { this.ngayGan = value; return this; }
        public VaiTroNguoiDung build() {
            return new VaiTroNguoiDung(maNguoiDung, maVaiTro, maNguoiGan, ngayGan);
        }
    }
}
