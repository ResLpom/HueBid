/*
  HueBid - READ ONLY persistence verification
  Run in SSMS after a tester registers or saves a product draft.
  Replace the two parameter values. This script does not modify data.
*/
USE HueBid;
GO

DECLARE @Email VARCHAR(255) = 'replace-with-tester-email@example.com';
DECLARE @MaTaiSanHienThi VARCHAR(30) = 'replace-with-asset-code';

PRINT '00 - V13 prerequisites';
SELECT
    CASE WHEN EXISTS (SELECT 1 FROM dbo.flyway_schema_history WHERE version = '13' AND success = 1)
         THEN 1 ELSE 0 END AS V13DaThanhCong,
    OBJECT_ID(N'dbo.usp_CapMaTaiSanHienThi', N'P') AS ObjectIdCapMaTaiSan,
    COL_LENGTH(N'dbo.TAISANDAUGIA', N'MaTaiSanHienThi') AS MaTaiSanHienThiColumnBytes,
    OBJECT_ID(N'dbo.BODEM_MATAISAN', N'U') AS ObjectIdBoDem;

PRINT '01 - Account registration / OTP / eKYC persistence';
SELECT
    u.MaNguoiDung,
    u.Email,
    u.SoDienThoai,
    u.TrangThaiTaiKhoan,
    u.TaoLuc,
    p.HoTen,
    otp.TrangThai AS TrangThaiOTP,
    otp.TaoLuc AS OTPTaoLuc,
    ekyc.MaEKYC,
    ekyc.TrangThai AS TrangThaiEKYC,
    ekyc.NgayTao AS EKYCTaoLuc
FROM dbo.NGUOIDUNG u
LEFT JOIN dbo.HOSONGUOIDUNG p ON p.MaNguoiDung = u.MaNguoiDung
OUTER APPLY
(
    SELECT TOP (1) o.TrangThai, o.TaoLuc
    FROM dbo.NHATKYOTP o
    WHERE o.MaNguoiDung = u.MaNguoiDung
      AND o.MucDich = 'REGISTRATION'
    ORDER BY o.TaoLuc DESC, o.MaOTP DESC
) otp
OUTER APPLY
(
    SELECT TOP (1) x.MaEKYC, x.TrangThai, x.NgayTao
    FROM dbo.XACMINHEKYC x
    WHERE x.MaNguoiDung = u.MaNguoiDung
    ORDER BY x.NgayTao DESC, x.MaEKYC DESC
) ekyc
WHERE u.Email = @Email;

PRINT '02 - Product draft / category / generated display code persistence';
SELECT
    t.MaTaiSan,
    t.MaTaiSanHienThi,
    t.MaNguoiDung,
    u.Email AS EmailNguoiTao,
    t.MaDanhMuc,
    d.TenDanhMuc,
    d.MaDanhMucCha,
    d.MaTienTo,
    t.TenTaiSan,
    t.CongKhai,
    y.MaYeuCau,
    y.TrangThaiYeuCau,
    y.GiaKhoiDiem,
    y.GiaDuTru,
    y.BuocGia,
    y.TienCocDeXuat,
    t.TaoLuc AS TaiSanTaoLuc,
    y.TaoLuc AS YeuCauTaoLuc
FROM dbo.TAISANDAUGIA t
JOIN dbo.NGUOIDUNG u ON u.MaNguoiDung = t.MaNguoiDung
JOIN dbo.DANHMUCTAISAN d ON d.MaDanhMuc = t.MaDanhMuc
LEFT JOIN dbo.YEUCAUDAUGIA y ON y.MaTaiSan = t.MaTaiSan
WHERE t.MaTaiSanHienThi = @MaTaiSanHienThi;

PRINT '03 - Verify generated-code counters';
SELECT MaTienTo, SoCuoiCung, CapNhatLuc
FROM dbo.BODEM_MATAISAN
ORDER BY MaTienTo;

PRINT '04 - Verify Flyway V13';
SELECT version, description, success
FROM dbo.flyway_schema_history
WHERE version = '13';
