/*
  HueBid LOCAL DEMO ONLY.
  1) Register a separate test account through the website.
  2) Verify its OTP so its account status becomes PENDING_EKYC.
  3) Replace the email below and run this script ONLY in HueBidDemo.
  This grants ADMIN to that local test account and sets it ACTIVE so it can
  approve eKYC submissions from a different test account.
  Never run this script against HueBid or a hosted/production database.
*/
USE [HueBidDemo];
GO

DECLARE @AdminEmail VARCHAR(255) = 'REPLACE_WITH_DEMO_ADMIN_EMAIL';
DECLARE @AdminId BIGINT;
DECLARE @AdminRoleId SMALLINT;

IF DB_NAME() <> N'HueBidDemo'
    THROW 51050, 'STOP: This script is allowed only in HueBidDemo.', 1;

IF @AdminEmail = 'REPLACE_WITH_DEMO_ADMIN_EMAIL'
    THROW 51051, 'Set @AdminEmail to the registered local demo admin email.', 1;

SELECT @AdminId = MaNguoiDung
FROM dbo.NGUOIDUNG
WHERE Email = @AdminEmail;

IF @AdminId IS NULL
    THROW 51052, 'No account with this email exists in HueBidDemo. Register it first.', 1;

IF NOT EXISTS (
    SELECT 1 FROM dbo.NGUOIDUNG
    WHERE MaNguoiDung = @AdminId
      AND TrangThaiTaiKhoan IN ('PENDING_EKYC', 'ACTIVE')
)
    THROW 51054, 'Verify the account OTP first; locked/unverified accounts cannot be promoted.', 1;

SELECT @AdminRoleId = MaVaiTro
FROM dbo.VAITRO
WHERE TenVaiTro = 'ADMIN' AND DangHoatDong = 1;

IF @AdminRoleId IS NULL
    THROW 51053, 'The ADMIN role is missing or inactive.', 1;

BEGIN TRY
    BEGIN TRANSACTION;

    UPDATE dbo.NGUOIDUNG
    SET TrangThaiTaiKhoan = 'ACTIVE',
        SoLanDangNhapSai = 0,
        KhoaDangNhapDen = NULL,
        CapNhatLuc = SYSUTCDATETIME()
    WHERE MaNguoiDung = @AdminId;

    IF NOT EXISTS (
        SELECT 1 FROM dbo.VAITRONGUOIDUNG
        WHERE MaNguoiDung = @AdminId AND MaVaiTro = @AdminRoleId
    )
    BEGIN
        INSERT INTO dbo.VAITRONGUOIDUNG(MaNguoiDung, MaVaiTro, MaNguoiGan, NgayGan)
        VALUES (@AdminId, @AdminRoleId, NULL, SYSUTCDATETIME());
    END;

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

SELECT nd.MaNguoiDung, nd.Email, nd.TrangThaiTaiKhoan,
       vt.TenVaiTro, vt.DangHoatDong AS VaiTroDangHoatDong
FROM dbo.NGUOIDUNG nd
JOIN dbo.VAITRONGUOIDUNG vtn ON vtn.MaNguoiDung = nd.MaNguoiDung
JOIN dbo.VAITRO vt ON vt.MaVaiTro = vtn.MaVaiTro
WHERE nd.MaNguoiDung = @AdminId;
GO
