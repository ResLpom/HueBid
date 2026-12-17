package com.huebid.backend.account.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.huebid.backend.account.entity.HoSoNguoiDung;

public interface HoSoNguoiDungRepository
        extends JpaRepository<HoSoNguoiDung, Long> {
}