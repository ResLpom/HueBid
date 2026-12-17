/*
  HueBid ACC - READ-ONLY login diagnosis
  Run this script in SSMS against the SAME database named in the Spring Boot
  startup log (databaseName=...). Do not run it against a guessed database.
  No password hash or OTP value is returned.
*/
SET NOCOUNT ON;

DECLARE @AdminEmail VARCHAR(255) = 'minhieu170225@gmail.com';

PRINT '00 - Database currently selected';
SELECT
    DB_NAME() AS DatabaseDangKetNoi,
    @@SERVERNAME AS SqlServer;

PRINT '01 - ADMIN account state and password format';
SELECT
    u.MaNguoiDung,
    u.Email,
    u.SoDienThoai,
    u.TrangThaiTaiKhoan,
    u.SoLanDangNhapSai,
    u.KhoaDangNhapDen,
    CASE
        WHEN u.MatKhauMaHoa LIKE '$2a$%'
          OR u.MatKhauMaHoa LIKE '$2b$%'
          OR u.MatKhauMaHoa LIKE '$2y$%'
        THEN 'BCrypt'
        ELSE 'Khong phai BCrypt / can kiem tra'
    END AS DinhDangMatKhau,
    u.TaoLuc,
    u.DangNhapGanNhatLuc
FROM dbo.NGUOIDUNG u
WHERE LOWER(u.Email) = LOWER(@AdminEmail);

PRINT '02 - Roles assigned to the ADMIN account';
SELECT
    u.MaNguoiDung,
    u.Email,
    u.TrangThaiTaiKhoan,
    r.MaVaiTro,
    r.TenVaiTro,
    r.DangHoatDong
FROM dbo.NGUOIDUNG u
LEFT JOIN dbo.VAITRONGUOIDUNG ur ON ur.MaNguoiDung = u.MaNguoiDung
LEFT JOIN dbo.VAITRO r ON r.MaVaiTro = ur.MaVaiTro
WHERE LOWER(u.Email) = LOWER(@AdminEmail)
ORDER BY r.TenVaiTro;

PRINT '03 - Latest eKYC status (ADMIN should not depend on eKYC)';
SELECT TOP (5)
    e.MaEKYC,
    e.MaNguoiDung,
    e.TrangThai,
    e.NgayTao,
    e.NgayKiemDuyet
FROM dbo.XACMINHEKYC e
JOIN dbo.NGUOIDUNG u ON u.MaNguoiDung = e.MaNguoiDung
WHERE LOWER(u.Email) = LOWER(@AdminEmail)
ORDER BY e.NgayTao DESC, e.MaEKYC DESC;

PRINT '04 - Required role rows';
SELECT MaVaiTro, TenVaiTro, DangHoatDong
FROM dbo.VAITRO
WHERE TenVaiTro IN ('ADMIN', 'BIDDER', 'SELLER')
ORDER BY TenVaiTro;
