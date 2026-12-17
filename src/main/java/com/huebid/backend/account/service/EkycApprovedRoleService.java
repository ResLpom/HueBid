package com.huebid.backend.account.service;

import com.huebid.backend.account.entity.VaiTro;
import com.huebid.backend.account.entity.VaiTroNguoiDung;
import com.huebid.backend.account.repository.VaiTroNguoiDungRepository;
import com.huebid.backend.account.repository.VaiTroRepository;
import com.huebid.backend.common.exception.BusinessException;
import org.springframework.stereotype.Service;

/**
 * Role provisioning is part of the ADMIN eKYC approval transaction.
 * Do not call this from registration, mock OCR or an unverified user flow.
 */
@Service
public class EkycApprovedRoleService {
    private final VaiTroRepository roles;
    private final VaiTroNguoiDungRepository assignments;

    public EkycApprovedRoleService(VaiTroRepository roles,
                                   VaiTroNguoiDungRepository assignments) {
        this.roles = roles;
        this.assignments = assignments;
    }

    public void grantBidderAndSeller(Long userId, Long approvingAdminId) {
        // An ADMIN has effective permissions for all modules without being
        // permanently persisted as a separate buyer/seller account.
        var adminRole = roles.findByTenVaiTro("ADMIN");
        if (adminRole.isPresent()
                && Boolean.TRUE.equals(adminRole.get().getDangHoatDong())
                && assignments.existsByMaNguoiDungAndMaVaiTro(userId,
                    adminRole.get().getMaVaiTro())) {
            return;
        }
        grant(userId, approvingAdminId, "BIDDER");
        grant(userId, approvingAdminId, "SELLER");
    }

    private void grant(Long userId, Long adminId, String roleName) {
        VaiTro role = roles.findByTenVaiTro(roleName)
                .orElseThrow(() -> new BusinessException("Chua cau hinh vai tro " + roleName));
        if (!Boolean.TRUE.equals(role.getDangHoatDong())) {
            throw new BusinessException("Vai tro " + roleName + " khong hoat dong");
        }
        if (!assignments.existsByMaNguoiDungAndMaVaiTro(userId, role.getMaVaiTro())) {
            assignments.save(new VaiTroNguoiDung(userId, role.getMaVaiTro(), adminId, null));
        }
    }
}
