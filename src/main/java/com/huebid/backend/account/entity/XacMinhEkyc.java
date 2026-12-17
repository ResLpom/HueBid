package com.huebid.backend.account.entity;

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

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "XACMINHEKYC", schema = "dbo")
public class XacMinhEkyc {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "MaEKYC")
    private Long maEkyc;

    @Column(name = "MaNguoiDung", nullable = false)
    private Long maNguoiDung;

    @Column(name = "SoCCCD", length = 20)
    private String soCccd;

    @Column(name = "AnhMatTruocCCCD", length = 255)
    private String anhMatTruocCccd;

    @Column(name = "AnhMatSauCCCD", length = 255)
    private String anhMatSauCccd;

    @Column(name = "AnhKhuonMatLive", length = 255)
    private String anhKhuonMatLive;

    @Column(name = "DiemKhopKhuonMat", precision = 5, scale = 2)
    private BigDecimal diemKhopKhuonMat;

    @Enumerated(EnumType.STRING)
    @Column(name = "TrangThai", nullable = false, length = 30)
    private TrangThaiEkyc trangThai;

    @Column(name = "LyDoTuChoi", length = 500)
    private String lyDoTuChoi;

    @Column(name = "MaAdminKiemDuyet")
    private Long maAdminKiemDuyet;

    @Column(name = "NgayKiemDuyet")
    private LocalDateTime ngayKiemDuyet;

    @Column(name = "NgayTao", nullable = false, updatable = false)
    private LocalDateTime ngayTao;

    @Column(name = "CapNhatLuc", nullable = false)
    private LocalDateTime capNhatLuc;

    public XacMinhEkyc() { }

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (trangThai == null) trangThai = TrangThaiEkyc.PENDING_EKYC;
        if (ngayTao == null) ngayTao = now;
        capNhatLuc = now;
    }

    @PreUpdate
    void preUpdate() {
        capNhatLuc = LocalDateTime.now(ZoneOffset.UTC);
    }

    public Long getMaEkyc() { return maEkyc; }
    public void setMaEkyc(Long value) { maEkyc = value; }
    public Long getMaNguoiDung() { return maNguoiDung; }
    public void setMaNguoiDung(Long value) { maNguoiDung = value; }
    public String getSoCccd() { return soCccd; }
    public void setSoCccd(String value) { soCccd = value; }
    public String getAnhMatTruocCccd() { return anhMatTruocCccd; }
    public void setAnhMatTruocCccd(String value) { anhMatTruocCccd = value; }
    public String getAnhMatSauCccd() { return anhMatSauCccd; }
    public void setAnhMatSauCccd(String value) { anhMatSauCccd = value; }
    public String getAnhKhuonMatLive() { return anhKhuonMatLive; }
    public void setAnhKhuonMatLive(String value) { anhKhuonMatLive = value; }
    public BigDecimal getDiemKhopKhuonMat() { return diemKhopKhuonMat; }
    public void setDiemKhopKhuonMat(BigDecimal value) { diemKhopKhuonMat = value; }
    public TrangThaiEkyc getTrangThai() { return trangThai; }
    public void setTrangThai(TrangThaiEkyc value) { trangThai = value; }
    public String getLyDoTuChoi() { return lyDoTuChoi; }
    public void setLyDoTuChoi(String value) { lyDoTuChoi = value; }
    public Long getMaAdminKiemDuyet() { return maAdminKiemDuyet; }
    public void setMaAdminKiemDuyet(Long value) { maAdminKiemDuyet = value; }
    public LocalDateTime getNgayKiemDuyet() { return ngayKiemDuyet; }
    public void setNgayKiemDuyet(LocalDateTime value) { ngayKiemDuyet = value; }
    public LocalDateTime getNgayTao() { return ngayTao; }
    public void setNgayTao(LocalDateTime value) { ngayTao = value; }
    public LocalDateTime getCapNhatLuc() { return capNhatLuc; }
    public void setCapNhatLuc(LocalDateTime value) { capNhatLuc = value; }
}
