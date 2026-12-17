/* HueBid - V5: eKYC foundation; preserves any existing XACMINHEKYC table.
   SQL Server 2014+, migrations V1-V4 must remain unchanged.
   Review schema first with 01_09_KiemTra_SQL.sql. */
IF OBJECT_ID(N'dbo.XACMINHEKYC', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.XACMINHEKYC
    (
        MaEKYC BIGINT IDENTITY(1,1) NOT NULL,
        MaNguoiDung BIGINT NOT NULL,
        SoCCCD VARCHAR(20) NULL,
        AnhMatTruocCCCD NVARCHAR(255) NULL,
        AnhMatSauCCCD NVARCHAR(255) NULL,
        AnhKhuonMatLive NVARCHAR(255) NULL,
        DiemKhopKhuonMat DECIMAL(5,2) NULL,
        TrangThai VARCHAR(30) NOT NULL
            CONSTRAINT DF_XACMINHEKYC_TrangThai DEFAULT 'PENDING_EKYC',
        LyDoTuChoi NVARCHAR(500) NULL,
        MaAdminKiemDuyet BIGINT NULL,
        NgayKiemDuyet DATETIME2(3) NULL,
        NgayTao DATETIME2(3) NOT NULL
            CONSTRAINT DF_XACMINHEKYC_NgayTao DEFAULT SYSUTCDATETIME(),
        CapNhatLuc DATETIME2(3) NOT NULL
            CONSTRAINT DF_XACMINHEKYC_CapNhatLuc DEFAULT SYSUTCDATETIME(),
        CONSTRAINT PK_XACMINHEKYC PRIMARY KEY (MaEKYC),
        CONSTRAINT FK_XACMINHEKYC_NGUOIDUNG
            FOREIGN KEY (MaNguoiDung) REFERENCES dbo.NGUOIDUNG(MaNguoiDung),
        CONSTRAINT FK_XACMINHEKYC_ADMIN
            FOREIGN KEY (MaAdminKiemDuyet) REFERENCES dbo.NGUOIDUNG(MaNguoiDung),
        CONSTRAINT CK_XACMINHEKYC_TrangThai
            CHECK (TrangThai IN ('PENDING_EKYC','EKYC_REVIEWING','APPROVED','REJECTED')),
        CONSTRAINT CK_XACMINHEKYC_DiemKhop
            CHECK (DiemKhopKhuonMat IS NULL OR
                   DiemKhopKhuonMat BETWEEN 0 AND 100)
    );
END;
GO

/* Do not mark migration successful if an existing table lacks required columns. */
IF OBJECT_ID(N'dbo.XACMINHEKYC', N'U') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'MaEKYC') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'MaNguoiDung') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'SoCCCD') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'AnhMatTruocCCCD') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'AnhMatSauCCCD') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'AnhKhuonMatLive') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'DiemKhopKhuonMat') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'TrangThai') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'LyDoTuChoi') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'MaAdminKiemDuyet') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'NgayKiemDuyet') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'NgayTao') IS NULL
   OR COL_LENGTH(N'dbo.XACMINHEKYC', N'CapNhatLuc') IS NULL
BEGIN
    THROW 51001, 'XACMINHEKYC exists but is missing columns required by HueBid eKYC. Compare DB schema before proceeding.', 1;
END;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE name = 'UX_XACMINHEKYC_SoCCCD'
      AND object_id = OBJECT_ID(N'dbo.XACMINHEKYC')
)
BEGIN
    CREATE UNIQUE INDEX UX_XACMINHEKYC_SoCCCD
    ON dbo.XACMINHEKYC(SoCCCD)
    WHERE SoCCCD IS NOT NULL;
END;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE name = 'IX_XACMINHEKYC_MaNguoiDung'
      AND object_id = OBJECT_ID(N'dbo.XACMINHEKYC')
)
BEGIN
    CREATE INDEX IX_XACMINHEKYC_MaNguoiDung
    ON dbo.XACMINHEKYC(MaNguoiDung, NgayTao DESC);
END;
GO
