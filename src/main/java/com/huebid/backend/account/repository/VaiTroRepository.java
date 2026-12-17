package com.huebid.backend.account.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.huebid.backend.account.entity.VaiTro;

public interface VaiTroRepository
        extends JpaRepository<VaiTro, Short> {

    Optional<VaiTro> findByTenVaiTro(
            String tenVaiTro
    );

    boolean existsByTenVaiTro(
            String tenVaiTro
    );
}