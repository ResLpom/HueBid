package com.huebid.backend.account.entity;

import java.io.Serializable;
import java.util.Objects;


public class VaiTroNguoiDungId
        implements Serializable {

    private Long maNguoiDung;

    private Short maVaiTro;

    private static final long serialVersionUID = 1L;
    public VaiTroNguoiDungId() {}
    public VaiTroNguoiDungId(Long maNguoiDung, Short maVaiTro) {
        this.maNguoiDung = maNguoiDung;
        this.maVaiTro = maVaiTro;
    }
    public Long getMaNguoiDung() { return maNguoiDung; }
    public void setMaNguoiDung(Long value) { this.maNguoiDung = value; }
    public Short getMaVaiTro() { return maVaiTro; }
    public void setMaVaiTro(Short value) { this.maVaiTro = value; }
    @Override public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof VaiTroNguoiDungId)) return false;
        VaiTroNguoiDungId other = (VaiTroNguoiDungId) obj;
        return Objects.equals(maNguoiDung, other.maNguoiDung)
            && Objects.equals(maVaiTro, other.maVaiTro);
    }
    @Override public int hashCode() {
        return Objects.hash(maNguoiDung, maVaiTro);
    }
}
