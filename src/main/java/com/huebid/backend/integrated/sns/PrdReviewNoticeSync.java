package com.huebid.backend.integrated.sns;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Outbox-style PRD audit sync; does not modify existing PRD services. */
@Component
public class PrdReviewNoticeSync {
    private final JdbcTemplate jdbc; private final SnsService sns;
    public PrdReviewNoticeSync(JdbcTemplate jdbc,SnsService sns){this.jdbc=jdbc;this.sns=sns;}
    @Scheduled(fixedDelayString="${huebid.sns.prd-sync-ms:60000}",initialDelay=10000)
    @Transactional
    public void sync(){
        var events = jdbc.queryForList("""
            SELECT TOP (100) l.MaLichSuKiemDuyet,t.MaNguoiDung,t.MaTaiSan,
                   l.MaHanhDong,l.NoiDung
            FROM dbo.LICHSUKIEMDUYET l
            JOIN dbo.YEUCAUDAUGIA y ON y.MaYeuCau=l.MaYeuCau
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
            WHERE l.MaHanhDong IN ('REQUEST_SUPPLEMENT','APPROVE','REJECT')
              AND NOT EXISTS(SELECT 1 FROM dbo.THONGBAO n
                  WHERE n.KhoaChongTrungThongBao=CONCAT('PRD-',l.MaLichSuKiemDuyet))
            ORDER BY l.MaLichSuKiemDuyet
            """);
        // Fetch the result fully before INSERTs to avoid running statements while a
        // SQL Server result set is still streaming on the same JDBC connection.
        for (var row : events) {
            long eventId=((Number)row.get("MaLichSuKiemDuyet")).longValue();
            String status=String.valueOf(row.get("MaHanhDong"));
            sns.notifyUser(((Number)row.get("MaNguoiDung")).longValue(),"APPROVAL",
                "Kết quả kiểm duyệt tài sản",
                "Trạng thái: "+status+". "+String.valueOf(row.get("NoiDung")),
                "PRODUCT",((Number)row.get("MaTaiSan")).longValue(),
                "#/seller/reviews","PRD-"+eventId);
        }
    }
}
