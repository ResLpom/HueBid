package com.huebid.backend.product.media;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public class SellerProductFileRepository {
    public record PrivateRow(SellerProductFileDto info, String storageKey) {}

    private final JdbcTemplate jdbc;
    public SellerProductFileRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public long insert(long assetId, MediaKind kind, PrivateProductFileStore.Stored stored, int displayOrder) {
        String sql = """
                INSERT INTO dbo.TEPTAISAN
                  (MaTaiSan, LoaiTep, KhoaLuuTru, TenTepGoc, LoaiMIME,
                   DungLuongByte, CongKhai, ThuTuHienThi)
                VALUES (?, ?, ?, ?, ?, ?, 0, ?)
                """;
        KeyHolder holder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, new String[]{"MaTepTaiSan"});
            ps.setLong(1, assetId);
            ps.setString(2, kind.name());
            ps.setString(3, stored.key());
            ps.setString(4, stored.safeOriginalName());
            ps.setString(5, stored.mime());
            ps.setLong(6, stored.size());
            ps.setInt(7, displayOrder);
            return ps;
        }, holder);
        Number id = holder.getKey();
        if (id == null) throw new IllegalStateException("Khong lay duoc MaTepTaiSan");
        return id.longValue();
    }

    public List<SellerProductFileDto> list(long ownerId, long assetId) {
        String sql = SELECT_BASE + """
                 WHERE t.MaNguoiDung = ? AND t.MaTaiSan = ?
                 ORDER BY f.ThuTuHienThi, f.MaTepTaiSan
                """;
        return jdbc.query(sql, (rs, n) -> toDto(rs), ownerId, assetId);
    }

    public Optional<PrivateRow> findOwned(long ownerId, long assetId, long fileId) {
        String sql = SELECT_BASE + """
                 WHERE t.MaNguoiDung = ? AND t.MaTaiSan = ? AND f.MaTepTaiSan = ?
                """;
        return jdbc.query(sql, (rs, n) -> new PrivateRow(toDto(rs), rs.getString("KhoaLuuTru")),
                ownerId, assetId, fileId).stream().findFirst();
    }

    public int delete(long assetId, long fileId) {
        return jdbc.update("DELETE FROM dbo.TEPTAISAN WHERE MaTaiSan = ? AND MaTepTaiSan = ?", assetId, fileId);
    }

    private static final String SELECT_BASE = """
            SELECT f.MaTepTaiSan, f.MaTaiSan, f.LoaiTep, f.TenTepGoc,
                   f.LoaiMIME, f.DungLuongByte, f.CongKhai, f.ThuTuHienThi,
                   f.TaiLenLuc, f.KhoaLuuTru
            FROM dbo.TEPTAISAN f
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan = f.MaTaiSan
            """;

    private static SellerProductFileDto toDto(ResultSet rs) throws SQLException {
        Timestamp time = rs.getTimestamp("TaiLenLuc");
        return new SellerProductFileDto(
                rs.getLong("MaTepTaiSan"), rs.getLong("MaTaiSan"), rs.getString("LoaiTep"),
                rs.getString("TenTepGoc"), rs.getString("LoaiMIME"),
                rs.getLong("DungLuongByte"), rs.getBoolean("CongKhai"),
                rs.getInt("ThuTuHienThi"), time == null ? null : time.toLocalDateTime());
    }
}
