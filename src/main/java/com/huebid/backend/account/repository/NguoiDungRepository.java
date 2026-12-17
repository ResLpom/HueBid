package com.huebid.backend.account.repository;

import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.huebid.backend.account.entity.NguoiDung;

public interface NguoiDungRepository extends JpaRepository<NguoiDung, Long> {

    Optional<NguoiDung> findByEmailIgnoreCase(String email);
    Optional<NguoiDung> findBySoDienThoai(String soDienThoai);
    Optional<NguoiDung> findByTenDangNhapIgnoreCase(String tenDangNhap);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsBySoDienThoai(String soDienThoai);
    boolean existsByTenDangNhapIgnoreCase(String tenDangNhap);

    // Serialize send/verify for one user, preventing two simultaneous OTP approvals.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from NguoiDung u where u.maNguoiDung = :maNguoiDung")
    Optional<NguoiDung> findForOtpUpdate(@Param("maNguoiDung") Long maNguoiDung);
}
