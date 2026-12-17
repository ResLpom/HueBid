package com.huebid.backend.account.ekyc;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import com.huebid.backend.account.entity.*;
import com.huebid.backend.account.exception.LoginException;
import com.huebid.backend.account.repository.*;
import com.huebid.backend.account.service.EkycAdminAuthorization;

class EkycAdminAuthorizationTest {
    @Test void checksLiveRoleInDb() {
        var users = mock(NguoiDungRepository.class);
        var roles = mock(VaiTroRepository.class);
        var userRoles = mock(VaiTroNguoiDungRepository.class);
        var auth = new EkycAdminAuthorization(users, roles, userRoles);
        var admin = new NguoiDung();
        admin.setTrangThaiTaiKhoan(TrangThaiTaiKhoan.ACTIVE);
        var role = new VaiTro();
        role.setMaVaiTro((short) 3);
        role.setDangHoatDong(true);
        when(users.findById(9L)).thenReturn(Optional.of(admin));
        when(roles.findByTenVaiTro("ADMIN")).thenReturn(Optional.of(role));
        when(userRoles.existsByMaNguoiDungAndMaVaiTro(9L, (short) 3)).thenReturn(false);
        assertThrows(LoginException.class, () -> auth.requireActiveAdmin(9L));
        when(userRoles.existsByMaNguoiDungAndMaVaiTro(9L, (short) 3)).thenReturn(true);
        assertDoesNotThrow(() -> auth.requireActiveAdmin(9L));
        admin.setTrangThaiTaiKhoan(TrangThaiTaiKhoan.LOCKED);
        assertThrows(LoginException.class, () -> auth.requireActiveAdmin(9L));
    }
}
