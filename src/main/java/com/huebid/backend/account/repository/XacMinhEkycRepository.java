package com.huebid.backend.account.repository;

import com.huebid.backend.account.entity.TrangThaiEkyc;
import com.huebid.backend.account.entity.XacMinhEkyc;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface XacMinhEkycRepository extends JpaRepository<XacMinhEkyc, Long> {
    Optional<XacMinhEkyc> findFirstByMaNguoiDungOrderByNgayTaoDesc(Long maNguoiDung);
    List<XacMinhEkyc> findByTrangThaiOrderByNgayTaoAsc(TrangThaiEkyc trangThai);
    boolean existsBySoCccdAndMaNguoiDungNot(String soCccd, Long maNguoiDung);
    boolean existsByMaNguoiDungAndTrangThai(Long maNguoiDung, TrangThaiEkyc trangThai);
}
