package com.huebid.backend.account.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import com.huebid.backend.account.entity.NguoiDung;
import com.huebid.backend.account.entity.TrangThaiTaiKhoan;
import com.huebid.backend.account.entity.VaiTro;
import com.huebid.backend.account.exception.LoginException;
import com.huebid.backend.account.repository.NguoiDungRepository;
import com.huebid.backend.account.repository.VaiTroNguoiDungRepository;
import com.huebid.backend.account.repository.VaiTroRepository;

/** Re-check ADMIN in database per request to block access after role revocation. */
@Service
public class EkycAdminAuthorization {
    private final NguoiDungRepository users;
    private final VaiTroRepository roles;
    private final VaiTroNguoiDungRepository userRoles;

    public EkycAdminAuthorization(NguoiDungRepository users, VaiTroRepository roles,
                                  VaiTroNguoiDungRepository userRoles) {
        this.users = users;
        this.roles = roles;
        this.userRoles = userRoles;
    }

    public void requireActiveAdmin(Long adminId) {
        if (adminId == null || adminId <= 0) {
            throw new LoginException(HttpStatus.FORBIDDEN, "Khong co quyen ADMIN");
        }
        NguoiDung admin = users.findById(adminId)
                .orElseThrow(() -> new LoginException(HttpStatus.FORBIDDEN, "Khong co quyen ADMIN"));
        if (admin.getTrangThaiTaiKhoan() != TrangThaiTaiKhoan.ACTIVE) {
            throw new LoginException(HttpStatus.FORBIDDEN, "Tai khoan ADMIN chua ACTIVE");
        }
        VaiTro role = roles.findByTenVaiTro("ADMIN")
                .orElseThrow(() -> new LoginException(HttpStatus.FORBIDDEN, "Chua duoc cap quyen ADMIN"));
        if (!Boolean.TRUE.equals(role.getDangHoatDong())
                || !userRoles.existsByMaNguoiDungAndMaVaiTro(adminId, role.getMaVaiTro())) {
            throw new LoginException(HttpStatus.FORBIDDEN, "Quyen ADMIN da bi thu hoi hoac khong hop le");
        }
    }
}
