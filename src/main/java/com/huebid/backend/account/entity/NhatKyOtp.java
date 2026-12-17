package com.huebid.backend.account.entity;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import jakarta.persistence.*;


@Entity
@Table(name = "NHATKYOTP")
public class NhatKyOtp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "MaOTP")
    private Long maOtp;

    @Column(
            name = "MaNguoiDung",
            nullable = false
    )
    private Long maNguoiDung;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "MucDich",
            nullable = false,
            length = 30
    )
    private MucDichOtp mucDich;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "KenhGui",
            nullable = false,
            length = 10
    )
    private KenhGuiOtp kenhGui;

    @Column(
            name = "ThongTinLienHe",
            nullable = false,
            length = 255
    )
    private String thongTinLienHe;

    @Column(
            name = "MaOTPBam",
            nullable = false,
            length = 100
    )
    private String maOtpBam;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "TrangThai",
            nullable = false,
            length = 20
    )
    private TrangThaiOtp trangThai;

    @Column(
            name = "SoLanThu",
            nullable = false
    )
    private Integer soLanThu;

    @Column(
            name = "ThoiGianHetHan",
            nullable = false
    )
    private LocalDateTime thoiGianHetHan;

    @Column(name = "ThoiGianXacMinh")
    private LocalDateTime thoiGianXacMinh;

    @Column(
            name = "TaoLuc",
            nullable = false,
            updatable = false
    )
    private LocalDateTime taoLuc;

    @PrePersist
    public void prePersist() {

        if (trangThai == null) {
            trangThai = TrangThaiOtp.PENDING;
        }

        if (soLanThu == null) {
            soLanThu = 0;
        }

        if (taoLuc == null) {
            taoLuc = LocalDateTime.now(ZoneOffset.UTC);
        }
    }

    public NhatKyOtp() {}
    public NhatKyOtp(Long maOtp, Long maNguoiDung, MucDichOtp mucDich, KenhGuiOtp kenhGui, String thongTinLienHe, String maOtpBam, TrangThaiOtp trangThai, Integer soLanThu, LocalDateTime thoiGianHetHan, LocalDateTime thoiGianXacMinh, LocalDateTime taoLuc) {
        this.maOtp = maOtp;
        this.maNguoiDung = maNguoiDung;
        this.mucDich = mucDich;
        this.kenhGui = kenhGui;
        this.thongTinLienHe = thongTinLienHe;
        this.maOtpBam = maOtpBam;
        this.trangThai = trangThai;
        this.soLanThu = soLanThu;
        this.thoiGianHetHan = thoiGianHetHan;
        this.thoiGianXacMinh = thoiGianXacMinh;
        this.taoLuc = taoLuc;
    }
    public Long getMaOtp() { return this.maOtp; }
    public void setMaOtp(Long value) { this.maOtp = value; }
    public Long getMaNguoiDung() { return this.maNguoiDung; }
    public void setMaNguoiDung(Long value) { this.maNguoiDung = value; }
    public MucDichOtp getMucDich() { return this.mucDich; }
    public void setMucDich(MucDichOtp value) { this.mucDich = value; }
    public KenhGuiOtp getKenhGui() { return this.kenhGui; }
    public void setKenhGui(KenhGuiOtp value) { this.kenhGui = value; }
    public String getThongTinLienHe() { return this.thongTinLienHe; }
    public void setThongTinLienHe(String value) { this.thongTinLienHe = value; }
    public String getMaOtpBam() { return this.maOtpBam; }
    public void setMaOtpBam(String value) { this.maOtpBam = value; }
    public TrangThaiOtp getTrangThai() { return this.trangThai; }
    public void setTrangThai(TrangThaiOtp value) { this.trangThai = value; }
    public Integer getSoLanThu() { return this.soLanThu; }
    public void setSoLanThu(Integer value) { this.soLanThu = value; }
    public LocalDateTime getThoiGianHetHan() { return this.thoiGianHetHan; }
    public void setThoiGianHetHan(LocalDateTime value) { this.thoiGianHetHan = value; }
    public LocalDateTime getThoiGianXacMinh() { return this.thoiGianXacMinh; }
    public void setThoiGianXacMinh(LocalDateTime value) { this.thoiGianXacMinh = value; }
    public LocalDateTime getTaoLuc() { return this.taoLuc; }
    public void setTaoLuc(LocalDateTime value) { this.taoLuc = value; }
    public static Builder builder() { return new Builder(); }
    public static final class Builder {
        private Long maOtp;
        private Long maNguoiDung;
        private MucDichOtp mucDich;
        private KenhGuiOtp kenhGui;
        private String thongTinLienHe;
        private String maOtpBam;
        private TrangThaiOtp trangThai;
        private Integer soLanThu;
        private LocalDateTime thoiGianHetHan;
        private LocalDateTime thoiGianXacMinh;
        private LocalDateTime taoLuc;
        public Builder maOtp(Long value) { this.maOtp = value; return this; }
        public Builder maNguoiDung(Long value) { this.maNguoiDung = value; return this; }
        public Builder mucDich(MucDichOtp value) { this.mucDich = value; return this; }
        public Builder kenhGui(KenhGuiOtp value) { this.kenhGui = value; return this; }
        public Builder thongTinLienHe(String value) { this.thongTinLienHe = value; return this; }
        public Builder maOtpBam(String value) { this.maOtpBam = value; return this; }
        public Builder trangThai(TrangThaiOtp value) { this.trangThai = value; return this; }
        public Builder soLanThu(Integer value) { this.soLanThu = value; return this; }
        public Builder thoiGianHetHan(LocalDateTime value) { this.thoiGianHetHan = value; return this; }
        public Builder thoiGianXacMinh(LocalDateTime value) { this.thoiGianXacMinh = value; return this; }
        public Builder taoLuc(LocalDateTime value) { this.taoLuc = value; return this; }
        public NhatKyOtp build() {
            return new NhatKyOtp(maOtp, maNguoiDung, mucDich, kenhGui, thongTinLienHe, maOtpBam, trangThai, soLanThu, thoiGianHetHan, thoiGianXacMinh, taoLuc);
        }
    }
}
