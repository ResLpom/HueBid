package com.huebid.backend.account.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.huebid.backend.account.entity.MucDichOtp;
import com.huebid.backend.account.entity.NhatKyOtp;
import com.huebid.backend.account.entity.TrangThaiOtp;

public interface NhatKyOtpRepository extends JpaRepository<NhatKyOtp, Long> {

    boolean existsByMaNguoiDungAndMucDichAndKenhGuiAndTrangThaiAndThongTinLienHe(
            Long maNguoiDung, MucDichOtp mucDich,
            com.huebid.backend.account.entity.KenhGuiOtp kenhGui,
            TrangThaiOtp trangThai, String thongTinLienHe);


    Optional<NhatKyOtp> findFirstByMaNguoiDungAndMucDichAndTrangThaiOrderByTaoLucDesc(
            Long maNguoiDung, MucDichOtp mucDich, TrangThaiOtp trangThai);

    List<NhatKyOtp> findAllByMaNguoiDungAndMucDichAndTrangThai(
            Long maNguoiDung, MucDichOtp mucDich, TrangThaiOtp trangThai);

    Optional<NhatKyOtp> findFirstByMaNguoiDungAndMucDichOrderByTaoLucDesc(
            Long maNguoiDung, MucDichOtp mucDich);
}
