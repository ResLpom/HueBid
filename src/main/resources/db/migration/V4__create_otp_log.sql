/* HUEBID 01.08 - OTP. Safe if NHATKYOTP was manually created already.
   When pre-existing, compare its schema with DB Design V2.0 before running.
   All DATETIME2 values are UTC. Do not change V1/V2/V3 migrations. */
IF OBJECT_ID(N'dbo.NHATKYOTP', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.NHATKYOTP
    (
        MaOTP BIGINT IDENTITY(1,1) NOT NULL,
        MaNguoiDung BIGINT NOT NULL,
        MucDich VARCHAR(30) NOT NULL,
        KenhGui VARCHAR(10) NOT NULL,
        ThongTinLienHe VARCHAR(255) NOT NULL,
        MaOTPBam VARCHAR(100) NOT NULL,
        TrangThai VARCHAR(20) NOT NULL CONSTRAINT DF_NHATKYOTP_TrangThai DEFAULT 'PENDING',
        SoLanThu INT NOT NULL CONSTRAINT DF_NHATKYOTP_SoLanThu DEFAULT 0,
        ThoiGianHetHan DATETIME2(3) NOT NULL,
        ThoiGianXacMinh DATETIME2(3) NULL,
        TaoLuc DATETIME2(3) NOT NULL CONSTRAINT DF_NHATKYOTP_TaoLuc DEFAULT SYSUTCDATETIME(),

        CONSTRAINT PK_NHATKYOTP PRIMARY KEY (MaOTP),
        CONSTRAINT FK_NHATKYOTP_NGUOIDUNG FOREIGN KEY (MaNguoiDung)
            REFERENCES dbo.NGUOIDUNG(MaNguoiDung),
        CONSTRAINT CK_NHATKYOTP_MucDich CHECK (MucDich IN ('REGISTRATION','LOGIN')),
        CONSTRAINT CK_NHATKYOTP_KenhGui CHECK (KenhGui IN ('EMAIL','SMS')),
        CONSTRAINT CK_NHATKYOTP_TrangThai
            CHECK (TrangThai IN ('PENDING','VERIFIED','EXPIRED','CANCELLED')),
        CONSTRAINT CK_NHATKYOTP_SoLanThu CHECK (SoLanThu >= 0)
    );
END;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE name = N'IX_NHATKYOTP_XacMinh'
      AND object_id = OBJECT_ID(N'dbo.NHATKYOTP')
)
BEGIN
    CREATE INDEX IX_NHATKYOTP_XacMinh
    ON dbo.NHATKYOTP(MaNguoiDung, MucDich, TrangThai, TaoLuc DESC);
END;
GO
