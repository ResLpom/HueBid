package com.huebid.backend.integrated.auc;

import com.huebid.backend.integrated.common.V2Access;
import com.huebid.backend.integrated.ord.OrdService;
import com.huebid.backend.integrated.pay.PayService;
import com.huebid.backend.integrated.sns.SnsService;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Executable regression checks for AUC-UC09 and AUC-UC10 against SRS V2.0. */
class AucAdminActionsSrsV2Test {
    private final JdbcTemplate jdbc=mock(JdbcTemplate.class);
    private final V2Access access=mock(V2Access.class);
    private final PayService pay=mock(PayService.class);
    private final OrdService ord=mock(OrdService.class);
    private final SnsService sns=mock(SnsService.class);
    private final AucEventHub hub=mock(AucEventHub.class);
    private final AucService service=new AucService(jdbc,access,pay,ord,sns,hub);
    private final LocalDateTime now=LocalDateTime.of(2026,11,13,8,15,0);

    private void session(String state,long remainingMs){
        Map<String,Object> row=new HashMap<>();
        row.put("TrangThai",state);
        row.put("ServerNow",Timestamp.valueOf(now));
        row.put("ThoiGianKetThucHienTai",Timestamp.valueOf(now.plusSeconds(remainingMs/1000)));
        row.put("TamDungLuc",Timestamp.valueOf(now.minusSeconds(30)));
        row.put("ThoiGianConLaiMs",remainingMs);
        when(jdbc.queryForList(contains("WITH(UPDLOCK,HOLDLOCK)"),eq(11L)))
            .thenReturn(List.of(row));
    }

    @Test void pauseRequiresReasonAndNeverChangesRowOnInvalidInput(){
        session("ONGOING",120_000);
        assertThrows(ResponseStatusException.class,()->service.pauseResume(7,11,true,"  "));
        verify(jdbc,never()).update(anyString(),any(Object[].class));
        verifyNoInteractions(pay);
    }

    @Test void pausePersistsRemainingTimeReasonAndAudit(){
        session("ONGOING",120_000);
        service.pauseResume(7,11,true,"  Đường truyền có lỗi  ");
        verify(jdbc).update(contains("ThoiGianConLaiMs=?"),eq(120_000L),eq("Đường truyền có lỗi"),eq(11L));
        verify(jdbc).update(contains("INSERT INTO dbo.NHATKYPHIENDAUGIA"),
            eq(11L),eq(7L),eq("PAUSE"),eq("ONGOING"),eq("PAUSED"),
            eq("Đường truyền có lỗi"),eq(120_000L));
        verify(hub).afterCommit(eq(11L),eq("STATE"),any());
    }

    @Test void resumeUsesFrozenRemainingTimeRatherThanPastDeadline(){
        session("PAUSED",120_000);
        service.pauseResume(7,11,false,null);
        verify(jdbc).update(contains("ThoiGianKetThucHienTai=?"),
            eq(Timestamp.valueOf(now.plusSeconds(120))),eq(11L));
        verify(jdbc).update(contains("INSERT INTO dbo.NHATKYPHIENDAUGIA"),
            eq(11L),eq(7L),eq("RESUME"),eq("PAUSED"),eq("ONGOING"),isNull(),eq(120_000L));
    }

    @Test void canceledOrPausedAuctionCannotBeCanceledUnderUnresolvedSrsV2Rule(){
        session("PAUSED",120_000);
        assertThrows(ResponseStatusException.class,()->service.cancel(7,11,"Lý do đầy đủ"));
        verifyNoInteractions(pay);
    }

    @Test void adminCancelReleasesDepositsWithoutDeletingBids(){
        session("UPCOMING",120_000);
        service.cancel(7,11,"Hồ sơ bị phát hiện sai thông tin");
        verify(jdbc).update(contains("UPDATE dbo.PHIENDAUGIA SET TrangThai='CANCELED'"),
            eq("Hồ sơ bị phát hiện sai thông tin"),eq(11L));
        verify(pay).releaseUnwonDeposits(11L,null);
        verify(sns).notifyAuctionCanceled(11L);
        verify(hub).afterCommit(eq(11L),eq("STATE"),any());
    }

    @Test void cancelRejectsEmptyOrOversizedReason(){
        assertThrows(ResponseStatusException.class,()->AucService.requireReason(""));
        assertThrows(ResponseStatusException.class,()->AucService.requireReason("x".repeat(501)));
        assertEquals("Chi tiết",AucService.requireReason(" Chi tiết "));
    }
}
