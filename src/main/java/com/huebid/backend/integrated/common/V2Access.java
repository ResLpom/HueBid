package com.huebid.backend.integrated.common;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class V2Access {
    private final JdbcTemplate jdbc;
    public V2Access(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public long user(Jwt jwt) {
        if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "JWT required");
        try { long id = Long.parseLong(jwt.getSubject()); if(id > 0) return id; }
        catch (NumberFormatException ignored) { }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid JWT subject");
    }
    /** Evaluate persisted roles, not only the JWT, on every privileged operation. */
    public boolean isActiveAdmin(long userId) {
        Integer allowed = jdbc.queryForObject("""
            SELECT CASE WHEN EXISTS (
              SELECT 1 FROM dbo.NGUOIDUNG u
              JOIN dbo.VAITRONGUOIDUNG vr ON vr.MaNguoiDung=u.MaNguoiDung
              JOIN dbo.VAITRO r ON r.MaVaiTro=vr.MaVaiTro
              WHERE u.MaNguoiDung=? AND u.TrangThaiTaiKhoan='ACTIVE'
                AND r.TenVaiTro='ADMIN' AND r.DangHoatDong=1
            ) THEN 1 ELSE 0 END
            """, Integer.class, userId);
        return allowed != null && allowed == 1;
    }

    public void role(long userId, String role, boolean requireEkyc) {
        Integer allowed = jdbc.queryForObject("""
            SELECT CASE WHEN EXISTS (
              SELECT 1 FROM dbo.NGUOIDUNG u
              WHERE u.MaNguoiDung=? AND u.TrangThaiTaiKhoan='ACTIVE'
                AND (
                    EXISTS (
                      SELECT 1 FROM dbo.VAITRONGUOIDUNG vr
                      JOIN dbo.VAITRO r ON r.MaVaiTro=vr.MaVaiTro
                      WHERE vr.MaNguoiDung=u.MaNguoiDung
                        AND r.TenVaiTro='ADMIN' AND r.DangHoatDong=1
                    )
                    OR EXISTS (
                      SELECT 1 FROM dbo.VAITRONGUOIDUNG vr
                      JOIN dbo.VAITRO r ON r.MaVaiTro=vr.MaVaiTro
                      WHERE vr.MaNguoiDung=u.MaNguoiDung
                        AND r.TenVaiTro=? AND r.DangHoatDong=1
                        AND (?=0 OR EXISTS (
                            SELECT 1 FROM dbo.XACMINHEKYC x
                            WHERE x.MaNguoiDung=u.MaNguoiDung AND x.TrangThai='APPROVED'
                        ))
                    )
                )
            ) THEN 1 ELSE 0 END
            """, Integer.class, userId, role, requireEkyc ? 1 : 0);
        if (allowed == null || allowed != 1)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Requires ACTIVE account and role " + role
                            + (requireEkyc ? " with approved eKYC" : ""));
    }
    public void participant(long userId) {
        Integer ok=jdbc.queryForObject("""
            SELECT CASE WHEN EXISTS(SELECT 1 FROM dbo.NGUOIDUNG
              WHERE MaNguoiDung=? AND TrangThaiTaiKhoan='ACTIVE') THEN 1 ELSE 0 END
            """,Integer.class,userId);
        if(ok==null||ok!=1)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Account not ACTIVE");
    }
    public void orderParty(long userId, long orderId) {
        Long n=jdbc.queryForObject("""
            SELECT COUNT_BIG(*) FROM dbo.DONHANG WHERE MaDonHang=?
                AND (MaNguoiMua=? OR MaNguoiBan=?)
            """,Long.class,orderId,userId,userId);
        if((n==null||n!=1) && !isActiveAdmin(userId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Order not found");
    }
}
