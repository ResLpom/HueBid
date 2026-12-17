/* =========================================================
   HUEBID - ACCOUNT CORE
   Tables:
   - NGUOIDUNG
   - VAITRO
   - VAITRONGUOIDUNG
   ========================================================= */

CREATE TABLE dbo.NGUOIDUNG
(
    MaNguoiDung BIGINT IDENTITY(1,1) NOT NULL,

    TenDangNhap NVARCHAR(50) NULL,

    MatKhauMaHoa VARCHAR(100) NOT NULL,

    SoDienThoai VARCHAR(20) NULL,

    Email VARCHAR(255) NULL,

    TrangThaiTaiKhoan VARCHAR(30) NOT NULL
        CONSTRAINT DF_NGUOIDUNG_TrangThai
        DEFAULT 'UNVERIFIED',

    SoLanDangNhapSai INT NOT NULL
        CONSTRAINT DF_NGUOIDUNG_SoLanSai
        DEFAULT 0,

    KhoaDangNhapDen DATETIME2(3) NULL,

    DangNhapGanNhatLuc DATETIME2(3) NULL,

    TaoLuc DATETIME2(3) NOT NULL
        CONSTRAINT DF_NGUOIDUNG_TaoLuc
        DEFAULT SYSUTCDATETIME(),

    CapNhatLuc DATETIME2(3) NOT NULL
        CONSTRAINT DF_NGUOIDUNG_CapNhatLuc
        DEFAULT SYSUTCDATETIME(),

    CONSTRAINT PK_NGUOIDUNG
        PRIMARY KEY (MaNguoiDung),

    CONSTRAINT CK_NGUOIDUNG_TrangThai
        CHECK (
            TrangThaiTaiKhoan IN
            (
                'UNVERIFIED',
                'PENDING_EKYC',
                'ACTIVE',
                'LOCKED'
            )
        ),

    CONSTRAINT CK_NGUOIDUNG_LienHe
        CHECK (
            SoDienThoai IS NOT NULL
            OR Email IS NOT NULL
        )
);
GO


CREATE UNIQUE INDEX UX_NGUOIDUNG_TenDangNhap
ON dbo.NGUOIDUNG(TenDangNhap)
WHERE TenDangNhap IS NOT NULL;
GO


CREATE UNIQUE INDEX UX_NGUOIDUNG_SoDienThoai
ON dbo.NGUOIDUNG(SoDienThoai)
WHERE SoDienThoai IS NOT NULL;
GO


CREATE UNIQUE INDEX UX_NGUOIDUNG_Email
ON dbo.NGUOIDUNG(Email)
WHERE Email IS NOT NULL;
GO


/* ===================== VAITRO ===================== */

CREATE TABLE dbo.VAITRO
(
    MaVaiTro SMALLINT IDENTITY(1,1) NOT NULL,

    TenVaiTro VARCHAR(20) NOT NULL,

    MoTa NVARCHAR(255) NULL,

    DangHoatDong BIT NOT NULL
        CONSTRAINT DF_VAITRO_DangHoatDong
        DEFAULT 1,

    CONSTRAINT PK_VAITRO
        PRIMARY KEY (MaVaiTro),

    CONSTRAINT UQ_VAITRO_TenVaiTro
        UNIQUE (TenVaiTro),

    CONSTRAINT CK_VAITRO_TenVaiTro
        CHECK (
            TenVaiTro IN
            (
                'BIDDER',
                'SELLER',
                'ADMIN'
            )
        )
);
GO


/* ================= VAITRONGUOIDUNG ================= */

CREATE TABLE dbo.VAITRONGUOIDUNG
(
    MaNguoiDung BIGINT NOT NULL,

    MaVaiTro SMALLINT NOT NULL,

    MaNguoiGan BIGINT NULL,

    NgayGan DATETIME2(3) NOT NULL
        CONSTRAINT DF_VAITRONGUOIDUNG_NgayGan
        DEFAULT SYSUTCDATETIME(),

    CONSTRAINT PK_VAITRONGUOIDUNG
        PRIMARY KEY (
            MaNguoiDung,
            MaVaiTro
        ),

    CONSTRAINT FK_VTND_NGUOIDUNG
        FOREIGN KEY (MaNguoiDung)
        REFERENCES dbo.NGUOIDUNG(MaNguoiDung),

    CONSTRAINT FK_VTND_VAITRO
        FOREIGN KEY (MaVaiTro)
        REFERENCES dbo.VAITRO(MaVaiTro),

    CONSTRAINT FK_VTND_NGUOIGAN
        FOREIGN KEY (MaNguoiGan)
        REFERENCES dbo.NGUOIDUNG(MaNguoiDung)
);
GO


CREATE INDEX IX_VAITRONGUOIDUNG_MaVaiTro
ON dbo.VAITRONGUOIDUNG(MaVaiTro);
GO


/* ================= SEED ROLE ================= */

INSERT INTO dbo.VAITRO
(
    TenVaiTro,
    MoTa,
    DangHoatDong
)
VALUES
(
    'BIDDER',
    N'Người tham gia đấu giá',
    1
),
(
    'SELLER',
    N'Người sở hữu và đăng tài sản đấu giá',
    1
),
(
    'ADMIN',
    N'Quản trị viên hệ thống',
    1
);
GO