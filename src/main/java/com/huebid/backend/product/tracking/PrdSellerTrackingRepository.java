package com.huebid.backend.product.tracking;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class PrdSellerTrackingRepository {
    private final JdbcTemplate jdbc;

    public PrdSellerTrackingRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private static final String FROM_OWNED = """
            FROM dbo.YEUCAUDAUGIA y
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan = y.MaTaiSan
            WHERE t.MaNguoiDung = ?
            """;

    private static final String SELECT_SUMMARY = """
            SELECT y.MaYeuCau, y.MaTaiSan, t.TenTaiSan, y.TrangThaiYeuCau,
                   t.CongKhai, y.GuiDuyetLuc, y.PheDuyetLuc,
                   y.GhiChuKiemDuyetGanNhat
            """;

    public long count(long sellerId, String status) {
        String sql = "SELECT COUNT_BIG(*) " + FROM_OWNED;
        if (status != null) sql += " AND y.TrangThaiYeuCau = ?";
        Long n = status == null ? jdbc.queryForObject(sql, Long.class, sellerId)
                : jdbc.queryForObject(sql, Long.class, sellerId, status);
        return n == null ? 0L : n;
    }

    public List<PrdSellerTrackingDto.Summary> list(long sellerId, String status,
                                                   long offset, int size) {
        String sql = SELECT_SUMMARY + FROM_OWNED;
        if (status != null) sql += " AND y.TrangThaiYeuCau = ?";
        sql += " ORDER BY y.MaYeuCau DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        return status == null
                ? jdbc.query(sql, (rs, n) -> summary(rs), sellerId, offset, size)
                : jdbc.query(sql, (rs, n) -> summary(rs), sellerId, status, offset, size);
    }

    public Optional<PrdSellerTrackingDto.Summary> findOwned(long sellerId, long requestId) {
        String sql = SELECT_SUMMARY + FROM_OWNED + " AND y.MaYeuCau = ?";
        return jdbc.query(sql, (rs, n) -> summary(rs), sellerId, requestId)
                .stream().findFirst();
    }

    /** The service verifies ownership BEFORE invoking this query. */
    public List<PrdSellerTrackingDto.History> history(long requestId) {
        String sql = """
                SELECT h.MaLichSuKiemDuyet, h.MaHanhDong, h.NoiDung, h.TaoLuc
                FROM dbo.LICHSUKIEMDUYET h
                WHERE h.MaYeuCau = ?
                ORDER BY h.MaLichSuKiemDuyet ASC
                """;
        return jdbc.query(sql, (rs, n) -> new PrdSellerTrackingDto.History(
                rs.getLong("MaLichSuKiemDuyet"), rs.getString("MaHanhDong"),
                rs.getString("NoiDung"), date(rs, "TaoLuc")), requestId);
    }

    private static final String DECISION_FROM = """
            FROM dbo.LICHSUKIEMDUYET h
            JOIN dbo.YEUCAUDAUGIA y ON y.MaYeuCau = h.MaYeuCau
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan = y.MaTaiSan
            WHERE t.MaNguoiDung = ?
              AND h.MaHanhDong IN ('REQUEST_SUPPLEMENT', 'APPROVE', 'REJECT')
            """;

    public long countEvents(long sellerId) {
        Long n = jdbc.queryForObject("SELECT COUNT_BIG(*) " + DECISION_FROM,
                Long.class, sellerId);
        return n == null ? 0L : n;
    }

    public List<PrdSellerTrackingDto.Event> events(long sellerId, long offset, int size) {
        String sql = """
                SELECT h.MaLichSuKiemDuyet, h.MaYeuCau, y.MaTaiSan, t.TenTaiSan,
                       h.MaHanhDong, h.NoiDung, h.TaoLuc
                """ + DECISION_FROM + """
                ORDER BY h.MaLichSuKiemDuyet DESC
                OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
                """;
        return jdbc.query(sql, (rs, n) -> {
            String action = rs.getString("MaHanhDong");
            return new PrdSellerTrackingDto.Event(
                    rs.getLong("MaLichSuKiemDuyet"), rs.getLong("MaYeuCau"),
                    rs.getLong("MaTaiSan"), rs.getString("TenTaiSan"),
                    action, PrdSellerTrackingRules.title(action), rs.getString("NoiDung"),
                    date(rs, "TaoLuc"));
        }, sellerId, offset, size);
    }

    private static PrdSellerTrackingDto.Summary summary(ResultSet rs) throws SQLException {
        return new PrdSellerTrackingDto.Summary(
                rs.getLong("MaYeuCau"), rs.getLong("MaTaiSan"),
                rs.getString("TenTaiSan"), rs.getString("TrangThaiYeuCau"),
                rs.getBoolean("CongKhai"), date(rs, "GuiDuyetLuc"),
                date(rs, "PheDuyetLuc"), rs.getString("GhiChuKiemDuyetGanNhat"));
    }

    private static LocalDateTime date(ResultSet rs, String col) throws SQLException {
        Timestamp value = rs.getTimestamp(col);
        return value == null ? null : value.toLocalDateTime();
    }
}
