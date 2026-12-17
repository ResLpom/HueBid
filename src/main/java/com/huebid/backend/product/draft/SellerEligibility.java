package com.huebid.backend.product.draft;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Checks current roles and eKYC in DB on every request (JWT role alone is insufficient). */
@Service
public class SellerEligibility {
    private final JdbcTemplate jdbc;

    public SellerEligibility(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void requireEligible(long userId) {
        if (userId <= 0) throw new PrdApiException(HttpStatus.FORBIDDEN, "Khong du quyen SELLER");
        String sql = """
                SELECT CASE WHEN EXISTS (
                    SELECT 1 FROM dbo.NGUOIDUNG u
                    WHERE u.MaNguoiDung = ?
                      AND u.TrangThaiTaiKhoan = 'ACTIVE'
                      AND (
                          EXISTS (
                              SELECT 1 FROM dbo.VAITRONGUOIDUNG ur
                              JOIN dbo.VAITRO r ON r.MaVaiTro = ur.MaVaiTro
                              WHERE ur.MaNguoiDung = u.MaNguoiDung
                                AND r.TenVaiTro = 'ADMIN' AND r.DangHoatDong = 1
                          )
                          OR (
                              EXISTS (
                                  SELECT 1 FROM dbo.VAITRONGUOIDUNG ur
                                  JOIN dbo.VAITRO r ON r.MaVaiTro = ur.MaVaiTro
                                  WHERE ur.MaNguoiDung = u.MaNguoiDung
                                    AND r.TenVaiTro = 'SELLER' AND r.DangHoatDong = 1
                              )
                              AND EXISTS (
                                  SELECT 1 FROM dbo.XACMINHEKYC x
                                  WHERE x.MaNguoiDung = u.MaNguoiDung
                                    AND x.TrangThai = 'APPROVED'
                              )
                          )
                      )
                ) THEN 1 ELSE 0 END
                """;
        Integer allowed = jdbc.queryForObject(sql, Integer.class, userId);
        if (allowed == null || allowed != 1) {
            throw new PrdApiException(HttpStatus.FORBIDDEN,
                    "Can SELLER ACTIVE + eKYC APPROVED hoac ADMIN ACTIVE de dang tai san");
        }
    }
}
