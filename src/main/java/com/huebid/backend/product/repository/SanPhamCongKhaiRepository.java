
package com.huebid.backend.product.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.huebid.backend.product.dto.ChiTietSanPhamCongKhaiDto;
import com.huebid.backend.product.dto.SanPhamCongKhaiDto;
import com.huebid.backend.product.dto.TepCongKhaiDto;

@Repository
public class SanPhamCongKhaiRepository {

    private final JdbcTemplate jdbc;

    public SanPhamCongKhaiRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long count() {
        String sql = """
                SELECT COUNT_BIG(*)
                FROM dbo.TAISANDAUGIA t
                JOIN dbo.YEUCAUDAUGIA y ON y.MaTaiSan = t.MaTaiSan
                JOIN dbo.DANHMUCTAISAN d ON d.MaDanhMuc = t.MaDanhMuc
                WHERE t.CongKhai = 1
                  AND y.TrangThaiYeuCau = 'APPROVED'
                  AND d.DangHoatDong = 1
                """;

        Long count = jdbc.queryForObject(sql, Long.class);

        return count == null ? 0 : count;
    }

    public List<SanPhamCongKhaiDto> list(long offset, int limit) {
        String sql = """
                SELECT t.MaTaiSan, t.TenTaiSan, t.MaDanhMuc, d.TenDanhMuc,
                       t.TinhTrangTaiSan, y.GiaKhoiDiem,
                       (SELECT TOP (1) f.MaTepTaiSan
                        FROM dbo.TEPTAISAN f
                        WHERE f.MaTaiSan = t.MaTaiSan
                          AND f.CongKhai = 1
                          AND f.LoaiTep = 'IMAGE'
                        ORDER BY f.ThuTuHienThi, f.MaTepTaiSan) AS MaTepDaiDien
                FROM dbo.TAISANDAUGIA t
                JOIN dbo.YEUCAUDAUGIA y ON y.MaTaiSan = t.MaTaiSan
                JOIN dbo.DANHMUCTAISAN d ON d.MaDanhMuc = t.MaDanhMuc
                WHERE t.CongKhai = 1
                  AND y.TrangThaiYeuCau = 'APPROVED'
                  AND d.DangHoatDong = 1
                ORDER BY t.MaTaiSan DESC
                OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
                """;

        return jdbc.query(sql, (rs, rowNum) -> new SanPhamCongKhaiDto(
                rs.getLong("MaTaiSan"),
                rs.getString("TenTaiSan"),
                rs.getLong("MaDanhMuc"),
                rs.getString("TenDanhMuc"),
                rs.getString("TinhTrangTaiSan"),
                rs.getBigDecimal("GiaKhoiDiem"),
                nullableLong(rs.getObject("MaTepDaiDien"))
        ), offset, limit);
    }

    public Optional<ChiTietSanPhamCongKhaiDto> detail(long id) {
        String sql = """
                SELECT t.MaTaiSan, t.TenTaiSan, t.MaDanhMuc, d.TenDanhMuc,
                       t.MoTa, t.TinhTrangTaiSan, t.XuatXu, t.DiaDiemTaiSan,
                       y.GiaKhoiDiem, y.BuocGia
                FROM dbo.TAISANDAUGIA t
                JOIN dbo.YEUCAUDAUGIA y ON y.MaTaiSan = t.MaTaiSan
                JOIN dbo.DANHMUCTAISAN d ON d.MaDanhMuc = t.MaDanhMuc
                WHERE t.CongKhai = 1
                  AND y.TrangThaiYeuCau = 'APPROVED'
                  AND d.DangHoatDong = 1
                  AND t.MaTaiSan = ?
                """;

        List<ChiTietSanPhamCongKhaiDto> rows = jdbc.query(
                sql,
                (rs, rowNum) -> new ChiTietSanPhamCongKhaiDto(
                        rs.getLong("MaTaiSan"),
                        rs.getString("TenTaiSan"),
                        rs.getLong("MaDanhMuc"),
                        rs.getString("TenDanhMuc"),
                        rs.getString("MoTa"),
                        rs.getString("TinhTrangTaiSan"),
                        rs.getString("XuatXu"),
                        rs.getString("DiaDiemTaiSan"),
                        rs.getBigDecimal("GiaKhoiDiem"),
                        rs.getBigDecimal("BuocGia"),
                        List.of()
                ),
                id
        );

        if (rows.isEmpty()) {
            return Optional.empty();
        }

        ChiTietSanPhamCongKhaiDto asset = rows.get(0);

        return Optional.of(new ChiTietSanPhamCongKhaiDto(
                asset.maTaiSan(),
                asset.tenTaiSan(),
                asset.maDanhMuc(),
                asset.tenDanhMuc(),
                asset.moTa(),
                asset.tinhTrangTaiSan(),
                asset.xuatXu(),
                asset.diaDiemTaiSan(),
                asset.giaKhoiDiem(),
                asset.buocGia(),
                publicMedia(id)
        ));
    }

    public List<TepCongKhaiDto> publicMedia(long id) {
        String sql = """
                SELECT f.MaTepTaiSan, f.LoaiTep, f.LoaiMIME, f.ThuTuHienThi
                FROM dbo.TEPTAISAN f
                JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan = f.MaTaiSan
                JOIN dbo.YEUCAUDAUGIA y ON y.MaTaiSan = t.MaTaiSan
                JOIN dbo.DANHMUCTAISAN d ON d.MaDanhMuc = t.MaDanhMuc
                WHERE t.CongKhai = 1
                  AND y.TrangThaiYeuCau = 'APPROVED'
                  AND d.DangHoatDong = 1
                  AND t.MaTaiSan = ?
                  AND f.CongKhai = 1
                  AND f.LoaiTep IN ('IMAGE', 'VIDEO')
                ORDER BY f.ThuTuHienThi, f.MaTepTaiSan
                """;

        return jdbc.query(sql, (rs, rowNum) -> new TepCongKhaiDto(
                rs.getLong("MaTepTaiSan"),
                rs.getString("LoaiTep"),
                rs.getString("LoaiMIME"),
                rs.getInt("ThuTuHienThi")
        ), id);
    }

    private static Long nullableLong(Object value) {
        return value == null
                ? null
                : ((Number) value).longValue();
    }
}
