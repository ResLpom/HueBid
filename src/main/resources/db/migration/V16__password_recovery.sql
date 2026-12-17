/* ACC: password recovery without modifying prior applied Flyway migrations.
   SQL Server 2014 compatible; keep existing account and OTP data. */
IF OBJECT_ID(N'dbo.NGUOIDUNG', N'U') IS NOT NULL
   AND COL_LENGTH(N'dbo.NGUOIDUNG', N'PhienBanMatKhau') IS NULL
BEGIN
    ALTER TABLE dbo.NGUOIDUNG ADD PhienBanMatKhau INT NOT NULL
        CONSTRAINT DF_NGUOIDUNG_PhienBanMatKhau DEFAULT(0);
END;
GO

IF OBJECT_ID(N'dbo.NHATKYOTP', N'U') IS NOT NULL
BEGIN
    IF EXISTS (SELECT 1 FROM sys.check_constraints
               WHERE name=N'CK_NHATKYOTP_MucDich'
                 AND parent_object_id=OBJECT_ID(N'dbo.NHATKYOTP'))
        ALTER TABLE dbo.NHATKYOTP DROP CONSTRAINT CK_NHATKYOTP_MucDich;

    ALTER TABLE dbo.NHATKYOTP WITH CHECK
        ADD CONSTRAINT CK_NHATKYOTP_MucDich
        CHECK (MucDich IN ('REGISTRATION','LOGIN','PHONE_CHANGE','PASSWORD_RESET'));
END;
GO
