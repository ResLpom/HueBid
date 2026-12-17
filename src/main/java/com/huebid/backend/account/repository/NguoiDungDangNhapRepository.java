package com.huebid.backend.account.repository;

import java.util.Optional;
import java.util.List;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.huebid.backend.account.entity.NguoiDung;

/** Separate repository keeps the working registration / OTP repositories untouched. */
public interface NguoiDungDangNhapRepository extends JpaRepository<NguoiDung, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from NguoiDung u where lower(u.email) = lower(:email)")
    Optional<NguoiDung> findByEmailForLogin(@Param("email") String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from NguoiDung u where u.soDienThoai = :phone")
    Optional<NguoiDung> findByPhoneForLogin(@Param("phone") String phone);

    // Backward compatibility for numbers previously stored as 84/+84 or
    // with separators. Only evaluated when the indexed canonical lookup misses.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select u from NguoiDung u
            where replace(replace(replace(replace(replace(
                u.soDienThoai, ' ', ''), '-', ''), '.', ''), '(', ''), ')', '')
                in :phones
            """)
    List<NguoiDung> findByPhoneAliasesForLogin(@Param("phones") List<String> phoneVariants);
}
