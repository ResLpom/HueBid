package com.huebid.backend.account.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.huebid.backend.account.entity.VaiTroNguoiDung;
import com.huebid.backend.account.entity.VaiTroNguoiDungId;

public interface VaiTroNguoiDungRepository
        extends JpaRepository<
                VaiTroNguoiDung,
                VaiTroNguoiDungId
        > {

    List<VaiTroNguoiDung> findAllByMaNguoiDung(
            Long maNguoiDung
    );

    boolean existsByMaNguoiDungAndMaVaiTro(
            Long maNguoiDung,
            Short maVaiTro
    );

    void deleteByMaNguoiDungAndMaVaiTro(
            Long maNguoiDung,
            Short maVaiTro
    );
}