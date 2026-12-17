/* Diagnostic only: confirm test database and ACTIVE ADMIN accounts. */
SELECT DB_NAME() AS TenDatabase;

SELECT
    u.MaNguoiDung,
    u.TenDangNhap,
    u.TrangThaiTaiKhoan,
    r.TenVaiTro,
    r.DangHoatDong
FROM dbo.NGUOIDUNG u
JOIN dbo.VAITRONGUOIDUNG vr ON vr.MaNguoiDung = u.MaNguoiDung
JOIN dbo.VAITRO r ON r.MaVaiTro = vr.MaVaiTro
WHERE u.TrangThaiTaiKhoan = 'ACTIVE'
  AND r.TenVaiTro = 'ADMIN'
  AND r.DangHoatDong = 1
ORDER BY u.MaNguoiDung;
