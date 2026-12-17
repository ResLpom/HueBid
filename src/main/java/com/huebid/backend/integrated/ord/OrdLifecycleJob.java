package com.huebid.backend.integrated.ord;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Only sends overdue notifications and finalizes delivered orders after 72h dispute window.
 * Does NOT move money or forfeit deposits. */
@Component
public class OrdLifecycleJob {
    private static final Logger log=LoggerFactory.getLogger(OrdLifecycleJob.class);
    private final JdbcTemplate jdbc;
    private final OrdService orders;
    public OrdLifecycleJob(JdbcTemplate jdbc, OrdService orders){this.jdbc=jdbc;this.orders=orders;}

    @Scheduled(fixedDelayString="${huebid.ord.check-ms:60000}",initialDelay=30000)
    public void run(){
        List<Long> due=jdbc.queryForList("""
            SELECT TOP(50) MaDonHang FROM dbo.DONHANG WITH(READPAST)
            WHERE TrangThaiThanhToan='UNPAID' AND HanThanhToan<SYSUTCDATETIME()
              AND NgayThongBaoQuaHan IS NULL
            ORDER BY HanThanhToan,MaDonHang
            """,Long.class);
        for(Long id:due){ try{orders.remindOverdue(id);}catch(Exception ex){log.warn("Overdue notice failed for order {}",id,ex);} }
        List<Long> delivered=jdbc.queryForList("""
            SELECT TOP(50) MaDonHang FROM dbo.DONHANG WITH(READPAST)
            WHERE TrangThaiDonHang='DELIVERED' AND TrangThaiThanhToan='PAID'
              AND NgayNhanHang<=DATEADD(HOUR,-72,SYSUTCDATETIME())
            ORDER BY NgayNhanHang,MaDonHang
            """,Long.class);
        for(Long id:delivered){ try{orders.completeDelivered(id);}catch(Exception ex){log.warn("Complete order failed for {}",id,ex);} }
    }
}
