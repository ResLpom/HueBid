package com.huebid.backend.integrated.auc;

import com.huebid.backend.integrated.common.V2Access;
import com.huebid.backend.integrated.ord.OrdService;
import com.huebid.backend.integrated.pay.PayService;
import com.huebid.backend.integrated.sns.SnsService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class AucEligibleRequestsTest {
    @Test
    void adminCanChooseApprovedPublicRequestWithoutExistingSession() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        V2Access access = mock(V2Access.class);
        AucService service = new AucService(jdbc, access, mock(PayService.class),
                mock(OrdService.class), mock(SnsService.class), mock(AucEventHub.class));
        Map<String,Object> request = Map.of(
                "MaYeuCau", 2L, "MaTaiSan", 5L,
                "MaTaiSanHienThi", "10001", "TenTaiSan", "Biển số đẹp 81C-29999");
        when(jdbc.queryForList(anyString())).thenReturn(List.of(request));

        List<Map<String,Object>> result = service.eligibleRequests(9L);

        assertEquals(1, result.size());
        assertEquals(2L, result.get(0).get("MaYeuCau"));
        assertEquals("Biển số đẹp 81C-29999", result.get(0).get("TenTaiSan"));
        verify(access).role(9L, "ADMIN", false);
        ArgumentCaptor<String> query = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(query.capture());
        assertTrue(query.getValue().contains("TrangThaiYeuCau='APPROVED'"));
        assertTrue(query.getValue().contains("t.CongKhai=1"));
        assertTrue(query.getValue().contains("NOT EXISTS"));
        assertTrue(query.getValue().contains("PHIENDAUGIA"));
    }
}
