package com.huebid.backend.product.draft;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class SellerDraftRepository {
    private final JdbcTemplate jdbc;

    public SellerDraftRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public boolean categoryIsActive(long id) {
        String sql = "SELECT COUNT_BIG(*) FROM dbo.DANHMUCTAISAN WHERE MaDanhMuc = ? AND DangHoatDong = 1";
        Long count = jdbc.queryForObject(sql, Long.class, id);
        return count != null && count > 0;
    }

    public long createAsset(long ownerId, SellerDraftRequest r) {
        // V13 makes MaTaiSanHienThi NOT NULL. Allocate the display code inside
        // the same transaction as the asset insert; a failed insert rolls the
        // counter back as well. The procedure resolves child categories to
        // their root prefix and serializes concurrent allocations.
        String displayCode = nextAssetDisplayCode(r.maDanhMuc());
        String sql = """
                INSERT INTO dbo.TAISANDAUGIA
                  (MaNguoiDung, MaDanhMuc, MaTaiSanHienThi, TenTaiSan, MoTa, TinhTrangTaiSan,
                   XuatXu, DiaDiemTaiSan, GhiChuSoHuu, CongKhai)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
                """;
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, new String[]{"MaTaiSan"});
            ps.setLong(1, ownerId);
            ps.setLong(2, r.maDanhMuc());
            ps.setString(3, displayCode);
            ps.setString(4, r.tenTaiSan().trim());
            ps.setString(5, r.moTa());
            ps.setString(6, r.tinhTrangTaiSan());
            ps.setString(7, r.xuatXu());
            ps.setString(8, r.diaDiemTaiSan());
            ps.setString(9, r.ghiChuSoHuu());
            return ps;
        }, keys);
        Number id = keys.getKey();
        if (id == null) throw new IllegalStateException("Khong lay duoc MaTaiSan");
        return id.longValue();
    }

    private String nextAssetDisplayCode(long categoryId) {
        return jdbc.execute((ConnectionCallback<String>) connection -> {
            try (CallableStatement call = connection.prepareCall(
                    "{call dbo.usp_CapMaTaiSanHienThi(?, ?)}")) {
                call.setLong(1, categoryId);
                call.registerOutParameter(2, Types.VARCHAR);
                call.execute();
                String code = call.getString(2);
                if (code == null || code.isBlank()) {
                    throw new IllegalStateException("Stored procedure khong cap duoc ma tai san hien thi");
                }
                return code;
            }
        });
    }

    public void createRequest(long assetId, SellerDraftRequest r) {
        String sql = """
                INSERT INTO dbo.YEUCAUDAUGIA
                    (MaTaiSan, TrangThaiYeuCau, GiaKhoiDiem, GiaDuTru, BuocGia,
                     TienCocDeXuat, ThoiGianBatDauDeXuat, ThoiGianKetThucDeXuat)
                VALUES (?, 'DRAFT', ?, ?, ?, ?, ?, ?)
                """;
        jdbc.update(sql, assetId, r.giaKhoiDiem(), r.giaDuTru(), r.buocGia(),
                r.tienCocDeXuat(), r.thoiGianBatDauDeXuat(), r.thoiGianKetThucDeXuat());
    }

    public Optional<SellerDraftResponse> findOwned(long ownerId, long assetId) {
        String sql = SELECT_BASE + " WHERE t.MaNguoiDung = ? AND t.MaTaiSan = ?";
        return jdbc.query(sql, (rs, n) -> row(rs), ownerId, assetId).stream().findFirst();
    }

    public long countMine(long ownerId) {
        String sql = """
                SELECT COUNT_BIG(*)
                FROM dbo.TAISANDAUGIA t
                JOIN dbo.YEUCAUDAUGIA y ON y.MaTaiSan = t.MaTaiSan
                WHERE t.MaNguoiDung = ?
                """;
        Long count = jdbc.queryForObject(sql, Long.class, ownerId);
        return count == null ? 0L : count;
    }

    public List<SellerDraftResponse> listMine(long ownerId, long offset, int size) {
        String sql = SELECT_BASE + """
                 WHERE t.MaNguoiDung = ?
                 ORDER BY t.MaTaiSan DESC
                 OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
                """;
        return jdbc.query(sql, (rs, n) -> row(rs), ownerId, offset, size);
    }

    /** Lock the request state before editing so ADMIN submission cannot race the edit. */
    public Optional<String> lockOwnedStatus(long ownerId, long assetId) {
        String sql = """
                SELECT y.TrangThaiYeuCau
                FROM dbo.YEUCAUDAUGIA y WITH (UPDLOCK, HOLDLOCK)
                JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan = y.MaTaiSan
                WHERE t.MaNguoiDung = ? AND t.MaTaiSan = ?
                """;
        return jdbc.query(sql, (rs, n) -> rs.getString(1), ownerId, assetId).stream().findFirst();
    }

    public void updateDraft(long ownerId, long assetId, SellerDraftRequest r) {
        Long currentCategory = jdbc.queryForObject(
                "SELECT MaDanhMuc FROM dbo.TAISANDAUGIA WHERE MaTaiSan = ? AND MaNguoiDung = ?",
                Long.class, assetId, ownerId);
        String newDisplayCode = currentCategory != null && currentCategory.longValue() != r.maDanhMuc()
                ? nextAssetDisplayCode(r.maDanhMuc()) : null;
        String sqlAsset = """
                UPDATE dbo.TAISANDAUGIA
                SET MaDanhMuc = ?,
                    MaTaiSanHienThi = COALESCE(?, MaTaiSanHienThi),
                    TenTaiSan = ?, MoTa = ?, TinhTrangTaiSan = ?,
                    XuatXu = ?, DiaDiemTaiSan = ?, GhiChuSoHuu = ?,
                    CapNhatLuc = SYSUTCDATETIME()
                WHERE MaTaiSan = ? AND MaNguoiDung = ? AND CongKhai = 0
                """;
        int assets = jdbc.update(sqlAsset, r.maDanhMuc(), newDisplayCode, r.tenTaiSan().trim(), r.moTa(),
                r.tinhTrangTaiSan(), r.xuatXu(), r.diaDiemTaiSan(), r.ghiChuSoHuu(), assetId, ownerId);
        if (assets != 1) throw new IllegalStateException("Tai san khong con cho phep sua nhap");

        String sqlRequest = """
                UPDATE dbo.YEUCAUDAUGIA
                SET GiaKhoiDiem = ?, GiaDuTru = ?, BuocGia = ?, TienCocDeXuat = ?,
                    ThoiGianBatDauDeXuat = ?, ThoiGianKetThucDeXuat = ?,
                    CapNhatLuc = SYSUTCDATETIME()
                WHERE MaTaiSan = ? AND TrangThaiYeuCau IN ('DRAFT', 'NEED_SUPPLEMENT')
                """;
        int requests = jdbc.update(sqlRequest, r.giaKhoiDiem(), r.giaDuTru(), r.buocGia(),
                r.tienCocDeXuat(), r.thoiGianBatDauDeXuat(), r.thoiGianKetThucDeXuat(), assetId);
        if (requests != 1) throw new IllegalStateException("Yeu cau khong con o trang thai cho phep sua");
    }

    private static final String SELECT_BASE = """
            SELECT t.MaTaiSan, t.MaTaiSanHienThi, y.MaYeuCau, t.MaDanhMuc, t.TenTaiSan, t.MoTa,
                   t.TinhTrangTaiSan, t.XuatXu, t.DiaDiemTaiSan, t.GhiChuSoHuu,
                   y.GiaKhoiDiem, y.GiaDuTru, y.BuocGia, y.TienCocDeXuat,
                   y.ThoiGianBatDauDeXuat, y.ThoiGianKetThucDeXuat,
                   y.TrangThaiYeuCau, t.CongKhai, t.TaoLuc, t.CapNhatLuc
            FROM dbo.TAISANDAUGIA t
            JOIN dbo.YEUCAUDAUGIA y ON y.MaTaiSan = t.MaTaiSan
            """;

    private static SellerDraftResponse row(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new SellerDraftResponse(
                rs.getLong("MaTaiSan"), rs.getString("MaTaiSanHienThi"),
                rs.getLong("MaYeuCau"), rs.getLong("MaDanhMuc"),
                rs.getString("TenTaiSan"), rs.getString("MoTa"),
                rs.getString("TinhTrangTaiSan"), rs.getString("XuatXu"),
                rs.getString("DiaDiemTaiSan"), rs.getString("GhiChuSoHuu"),
                rs.getBigDecimal("GiaKhoiDiem"), rs.getBigDecimal("GiaDuTru"),
                rs.getBigDecimal("BuocGia"), rs.getBigDecimal("TienCocDeXuat"),
                date(rs, "ThoiGianBatDauDeXuat"), date(rs, "ThoiGianKetThucDeXuat"),
                rs.getString("TrangThaiYeuCau"), rs.getBoolean("CongKhai"),
                date(rs, "TaoLuc"), date(rs, "CapNhatLuc"));
    }

    private static LocalDateTime date(java.sql.ResultSet rs, String column)
            throws java.sql.SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toLocalDateTime();
    }
}
