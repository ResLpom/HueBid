package com.huebid.backend.product.review;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class PrdReviewRepository {
    public record FileStats(long images, long documents) {}
    public record ReviewState(long requestId, long assetId, String status) {}
    public record PrivateFile(String storageKey, String originalName, long size) {}

    private final JdbcTemplate jdbc;
    public PrdReviewRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public FileStats fileStats(long assetId) {
        String sql = """
                SELECT COALESCE(SUM(CASE WHEN LoaiTep='IMAGE' THEN CAST(1 AS BIGINT) ELSE 0 END),0) AS Images,
                       COALESCE(SUM(CASE WHEN LoaiTep='DOCUMENT' THEN CAST(1 AS BIGINT) ELSE 0 END),0) AS Documents
                FROM dbo.TEPTAISAN WHERE MaTaiSan = ?
                """;
        return jdbc.queryForObject(sql, (rs, n) -> new FileStats(rs.getLong("Images"), rs.getLong("Documents")), assetId);
    }

    public int submit(long ownerId, long assetId) {
        String sql = """
                UPDATE y SET TrangThaiYeuCau='PENDING_REVIEW', GuiDuyetLuc=SYSUTCDATETIME(),
                             CapNhatLuc=SYSUTCDATETIME(), GhiChuKiemDuyetGanNhat=NULL
                FROM dbo.YEUCAUDAUGIA y
                JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
                WHERE y.MaTaiSan=? AND t.MaNguoiDung=?
                  AND y.TrangThaiYeuCau IN ('DRAFT','NEED_SUPPLEMENT')
                """;
        return jdbc.update(sql, assetId, ownerId);
    }

    public Optional<ReviewState> lockReview(long requestId) {
        String sql = """
                SELECT y.MaYeuCau, y.MaTaiSan, y.TrangThaiYeuCau
                FROM dbo.YEUCAUDAUGIA y WITH (UPDLOCK, HOLDLOCK)
                WHERE y.MaYeuCau = ?
                """;
        return jdbc.query(sql, (rs,n) -> new ReviewState(rs.getLong(1), rs.getLong(2), rs.getString(3)),
                requestId).stream().findFirst();
    }

    public long countPending() {
        Long n = jdbc.queryForObject("SELECT COUNT_BIG(*) FROM dbo.YEUCAUDAUGIA WHERE TrangThaiYeuCau='PENDING_REVIEW'", Long.class);
        return n == null ? 0 : n;
    }

    public List<PrdReviewDto.Summary> pending(long offset, int size) {
        String sql = """
                SELECT y.MaYeuCau, y.MaTaiSan, t.MaTaiSanHienThi, t.TenTaiSan, t.MaNguoiDung,
                       h.HoTen AS TenNguoiBan, n.SoDienThoai AS SoDienThoaiNguoiBan,
                       y.TrangThaiYeuCau, y.GuiDuyetLuc
                FROM dbo.YEUCAUDAUGIA y
                JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
                LEFT JOIN dbo.NGUOIDUNG n ON n.MaNguoiDung=t.MaNguoiDung
                LEFT JOIN dbo.HOSONGUOIDUNG h ON h.MaNguoiDung=t.MaNguoiDung
                WHERE y.TrangThaiYeuCau='PENDING_REVIEW'
                ORDER BY y.GuiDuyetLuc ASC, y.MaYeuCau ASC
                OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
                """;
        return jdbc.query(sql, (rs,n)->new PrdReviewDto.Summary(
                rs.getLong("MaYeuCau"),rs.getLong("MaTaiSan"),rs.getString("MaTaiSanHienThi"),
                rs.getString("TenTaiSan"),rs.getLong("MaNguoiDung"),
                rs.getString("TenNguoiBan"),rs.getString("SoDienThoaiNguoiBan"),
                rs.getString("TrangThaiYeuCau"),date(rs,"GuiDuyetLuc")),offset,size);
    }

    public Optional<PrdReviewDto.Detail> detail(long requestId) {
        String sql = """
                SELECT y.MaYeuCau, y.MaTaiSan, t.MaTaiSanHienThi, t.MaNguoiDung AS MaNguoiBan,
                       h.HoTen AS TenNguoiBan, n.SoDienThoai AS SoDienThoaiNguoiBan,
                       t.TenTaiSan, t.MaDanhMuc, d.TenDanhMuc,
                       t.MoTa, t.TinhTrangTaiSan, t.XuatXu, t.DiaDiemTaiSan, t.GhiChuSoHuu,
                       y.GiaKhoiDiem, y.GiaDuTru, y.BuocGia, y.TienCocDeXuat,
                       y.TrangThaiYeuCau, t.CongKhai, y.GuiDuyetLuc, y.PheDuyetLuc,
                       y.GhiChuKiemDuyetGanNhat
                FROM dbo.YEUCAUDAUGIA y
                JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
                JOIN dbo.DANHMUCTAISAN d ON d.MaDanhMuc=t.MaDanhMuc
                LEFT JOIN dbo.NGUOIDUNG n ON n.MaNguoiDung=t.MaNguoiDung
                LEFT JOIN dbo.HOSONGUOIDUNG h ON h.MaNguoiDung=t.MaNguoiDung
                WHERE y.MaYeuCau=?
                """;
        List<PrdReviewDto.Detail> found = jdbc.query(sql,(rs,n) -> new PrdReviewDto.Detail(
                rs.getLong("MaYeuCau"), rs.getLong("MaTaiSan"), rs.getString("MaTaiSanHienThi"),
                rs.getLong("MaNguoiBan"), rs.getString("TenNguoiBan"),
                rs.getString("SoDienThoaiNguoiBan"), rs.getString("TenTaiSan"),
                rs.getLong("MaDanhMuc"),rs.getString("TenDanhMuc"),
                rs.getString("MoTa"),rs.getString("TinhTrangTaiSan"),rs.getString("XuatXu"),
                rs.getString("DiaDiemTaiSan"),rs.getString("GhiChuSoHuu"),
                rs.getBigDecimal("GiaKhoiDiem"),rs.getBigDecimal("GiaDuTru"),
                rs.getBigDecimal("BuocGia"),rs.getBigDecimal("TienCocDeXuat"),
                rs.getString("TrangThaiYeuCau"), rs.getBoolean("CongKhai"),
                date(rs,"GuiDuyetLuc"),date(rs,"PheDuyetLuc"),
                rs.getString("GhiChuKiemDuyetGanNhat"),List.of(),List.of()),requestId);
        if (found.isEmpty()) return Optional.empty();
        PrdReviewDto.Detail base=found.get(0);
        return Optional.of(new PrdReviewDto.Detail(base.maYeuCau(),base.maTaiSan(),base.maTaiSanHienThi(),
                base.maNguoiBan(),base.tenNguoiBan(),base.soDienThoaiNguoiBan(),
                base.tenTaiSan(),base.maDanhMuc(),base.tenDanhMuc(),base.moTa(),
                base.tinhTrangTaiSan(),base.xuatXu(),base.diaDiemTaiSan(),base.ghiChuSoHuu(),
                base.giaKhoiDiem(),base.giaDuTru(),base.buocGia(),base.tienCocDeXuat(),
                base.trangThaiYeuCau(),base.congKhai(),base.guiDuyetLuc(),base.pheDuyetLuc(),
                base.ghiChuKiemDuyetGanNhat(),files(base.maTaiSan()),history(requestId)));
    }

    public List<PrdReviewDto.FileInfo> files(long assetId) {
        String sql = """
                SELECT MaTepTaiSan, LoaiTep, TenTepGoc, LoaiMIME,
                       DungLuongByte, CongKhai, ThuTuHienThi
                FROM dbo.TEPTAISAN WHERE MaTaiSan=?
                ORDER BY ThuTuHienThi, MaTepTaiSan
                """;
        return jdbc.query(sql,(rs,n)->new PrdReviewDto.FileInfo(
                rs.getLong("MaTepTaiSan"),rs.getString("LoaiTep"),rs.getString("TenTepGoc"),
                rs.getString("LoaiMIME"),rs.getLong("DungLuongByte"),
                rs.getBoolean("CongKhai"),rs.getInt("ThuTuHienThi")),assetId);
    }

    public List<PrdReviewDto.History> history(long requestId) {
        String sql = """
                SELECT MaLichSuKiemDuyet, MaHanhDong, MaNguoiDung, NoiDung, TaoLuc
                FROM dbo.LICHSUKIEMDUYET WHERE MaYeuCau=?
                ORDER BY MaLichSuKiemDuyet
                """;
        return jdbc.query(sql,(rs,n)->new PrdReviewDto.History(
                rs.getLong("MaLichSuKiemDuyet"),rs.getString("MaHanhDong"),rs.getLong("MaNguoiDung"),
                rs.getString("NoiDung"),date(rs,"TaoLuc")), requestId);
    }

    public Optional<PrivateFile> privateFile(long requestId, long fileId) {
        String sql = """
                SELECT f.KhoaLuuTru, f.TenTepGoc, f.DungLuongByte
                FROM dbo.YEUCAUDAUGIA y
                JOIN dbo.TEPTAISAN f ON f.MaTaiSan=y.MaTaiSan
                WHERE y.MaYeuCau=? AND f.MaTepTaiSan=?
                """;
        return jdbc.query(sql,(rs,n)->new PrivateFile(rs.getString(1),rs.getString(2),rs.getLong(3)),
                requestId,fileId).stream().findFirst();
    }

    public void appendHistory(long requestId,long actorId,String action,String note) {
        String sql = """
                INSERT INTO dbo.LICHSUKIEMDUYET (MaYeuCau, MaNguoiDung, MaHanhDong, NoiDung)
                VALUES (?, ?, ?, ?)
                """;
        jdbc.update(sql,requestId,actorId,action,note);
    }

    public int changeState(long requestId,long adminId,String newState,String note) {
        String sql = """
                UPDATE dbo.YEUCAUDAUGIA
                SET TrangThaiYeuCau=?, MaNguoiDung=?,
                    PheDuyetLuc=CASE WHEN ?='APPROVED' THEN SYSUTCDATETIME() ELSE NULL END,
                    GhiChuKiemDuyetGanNhat=?, CapNhatLuc=SYSUTCDATETIME()
                WHERE MaYeuCau=? AND TrangThaiYeuCau='PENDING_REVIEW'
                """;
        return jdbc.update(sql,newState,adminId,newState,note,requestId);
    }

    public int publishAsset(long assetId) {
        return jdbc.update("UPDATE dbo.TAISANDAUGIA SET CongKhai=1, CapNhatLuc=SYSUTCDATETIME() WHERE MaTaiSan=? AND CongKhai=0",assetId);
    }

    public void publishMedia(long assetId) {
        // Original ownership documents are NEVER public, even after approval.
        jdbc.update("UPDATE dbo.TEPTAISAN SET CongKhai=CASE WHEN LoaiTep IN ('IMAGE','VIDEO') THEN 1 ELSE 0 END WHERE MaTaiSan=?",assetId);
    }

    public void hideAssetAndMedia(long assetId) {
        jdbc.update("UPDATE dbo.TAISANDAUGIA SET CongKhai=0, CapNhatLuc=SYSUTCDATETIME() WHERE MaTaiSan=?",assetId);
        jdbc.update("UPDATE dbo.TEPTAISAN SET CongKhai=0 WHERE MaTaiSan=?",assetId);
    }

    private static LocalDateTime date(ResultSet rs,String col) throws SQLException {
        Timestamp ts=rs.getTimestamp(col);
        return ts==null?null:ts.toLocalDateTime();
    }
}
