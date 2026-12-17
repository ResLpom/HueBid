package com.huebid.backend.account.ekyc;

import com.huebid.backend.account.entity.VaiTro;
import com.huebid.backend.account.entity.VaiTroNguoiDung;
import com.huebid.backend.account.repository.VaiTroRepository;
import com.huebid.backend.account.repository.VaiTroNguoiDungRepository;
import com.huebid.backend.account.service.EkycApprovedRoleService;
import com.huebid.backend.common.exception.BusinessException;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EkycApprovedRoleServiceTest {
    @Test
    void grantsBothRolesOnceAndTracksApprovingAdmin() {
        var roles = mock(VaiTroRepository.class);
        var users = mock(VaiTroNguoiDungRepository.class);
        when(roles.findByTenVaiTro("ADMIN")).thenReturn(Optional.empty());
        when(roles.findByTenVaiTro("BIDDER"))
                .thenReturn(Optional.of(new VaiTro((short) 1, "BIDDER", null, true)));
        when(roles.findByTenVaiTro("SELLER"))
                .thenReturn(Optional.of(new VaiTro((short) 2, "SELLER", null, true)));
        var service = new EkycApprovedRoleService(roles, users);
        service.grantBidderAndSeller(10002L, 10L);
        var captor = ArgumentCaptor.forClass(VaiTroNguoiDung.class);
        verify(users, times(2)).save(captor.capture());
        assertEquals((short) 1, captor.getAllValues().get(0).getMaVaiTro());
        assertEquals((short) 2, captor.getAllValues().get(1).getMaVaiTro());
        assertEquals(10L, captor.getAllValues().get(0).getMaNguoiGan());
    }

    @Test
    void existingRoleIsNotDuplicated() {
        var roles = mock(VaiTroRepository.class);
        var users = mock(VaiTroNguoiDungRepository.class);
        when(roles.findByTenVaiTro("ADMIN")).thenReturn(Optional.empty());
        when(roles.findByTenVaiTro("BIDDER"))
                .thenReturn(Optional.of(new VaiTro((short) 1, "BIDDER", null, true)));
        when(roles.findByTenVaiTro("SELLER"))
                .thenReturn(Optional.of(new VaiTro((short) 2, "SELLER", null, true)));
        when(users.existsByMaNguoiDungAndMaVaiTro(10002L, (short) 1)).thenReturn(true);
        new EkycApprovedRoleService(roles, users).grantBidderAndSeller(10002L, 10L);
        verify(users, times(1)).save(any(VaiTroNguoiDung.class));
    }

    @Test
    void adminDoesNotGetDuplicatePersistedRoles() {
        var roles = mock(VaiTroRepository.class);
        var users = mock(VaiTroNguoiDungRepository.class);
        when(roles.findByTenVaiTro("ADMIN"))
                .thenReturn(Optional.of(new VaiTro((short) 3, "ADMIN", null, true)));
        when(users.existsByMaNguoiDungAndMaVaiTro(10002L, (short) 3)).thenReturn(true);
        new EkycApprovedRoleService(roles, users).grantBidderAndSeller(10002L, 10L);
        verify(users, never()).save(any());
    }

    @Test
    void disabledRoleCausesApprovalTransactionToFail() {
        var roles = mock(VaiTroRepository.class);
        var users = mock(VaiTroNguoiDungRepository.class);
        when(roles.findByTenVaiTro("ADMIN")).thenReturn(Optional.empty());
        when(roles.findByTenVaiTro("BIDDER"))
                .thenReturn(Optional.of(new VaiTro((short) 1, "BIDDER", null, false)));
        assertThrows(BusinessException.class, () ->
            new EkycApprovedRoleService(roles, users).grantBidderAndSeller(10002L, 10L));
        verify(users, never()).save(any());
    }
}
