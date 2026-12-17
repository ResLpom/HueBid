package com.huebid.backend.integrated.auc;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** SYSTEM lifecycle worker: auto-open due sessions, then close every expired session. */
@Component
public class AutoEndJob {
    private final JdbcTemplate jdbc;
    private final AucService service;

    public AutoEndJob(JdbcTemplate jdbc,AucService service){
        this.jdbc=jdbc;
        this.service=service;
    }

    @Scheduled(fixedDelayString="${huebid.auc.end-check-ms:1000}",initialDelay=1000)
    public void processLifecycle(){
        service.openDueSessions();
        List<Long> expired=jdbc.queryForList("""
            SELECT TOP (50) MaPhien
            FROM dbo.PHIENDAUGIA WITH(READPAST,ROWLOCK)
            WHERE TrangThai IN ('ONGOING','UPCOMING')
              AND ThoiGianKetThucHienTai<=SYSUTCDATETIME()
            ORDER BY ThoiGianKetThucHienTai,MaPhien
            """,Long.class);
        for(Long sessionId:expired){
            try{
                service.finishSystem(sessionId);
            }catch(org.springframework.web.server.ResponseStatusException race){
                // A concurrent bid, manual close or lifecycle worker won the row lock.
                // The next scheduled cycle will re-evaluate the current persisted state.
            }
        }
    }
}
