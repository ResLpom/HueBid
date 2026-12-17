/*
    HueBid - V13: Ma so hien thi tai san theo danh muc
    SQL Server 2014+

    Nguyen tac:
    - GIU NGUYEN MaTaiSan (IDENTITY) lam khoa chinh va khoa ngoai noi bo.
    - Them MaTaiSanHienThi lam ma nghiep vu de hien thi cho nguoi dung.
    - Danh muc goc "Bien so xe" dung tien to 10 -> 10001, 10002...
    - Danh muc goc "Do co" dung tien to 20 -> 20001, 20002...
    - Danh muc con tu dong ke thua tien to cua danh muc goc.
    - Khong xoa tai san/tep/yeu cau/phien dau gia cu.
    - Danh muc khac duoc an (DangHoatDong=0), khong xoa vat ly.

    Luu y:
    - Dat file nay la V13__asset_category_codes.sql
    - Khong sua V6, V7, V12 da chay.
*/

IF OBJECT_ID(N'dbo.DANHMUCTAISAN', N'U') IS NULL
    THROW 51300, 'V13: DANHMUCTAISAN is missing. Apply PRD V6 first.', 1;

IF OBJECT_ID(N'dbo.TAISANDAUGIA', N'U') IS NULL
    THROW 51301, 'V13: TAISANDAUGIA is missing. Apply PRD V6 first.', 1;

IF COL_LENGTH(N'dbo.DANHMUCTAISAN', N'MaTienTo') IS NULL
    ALTER TABLE dbo.DANHMUCTAISAN ADD MaTienTo VARCHAR(2) NULL;

IF COL_LENGTH(N'dbo.TAISANDAUGIA', N'MaTaiSanHienThi') IS NULL
    ALTER TABLE dbo.TAISANDAUGIA ADD MaTaiSanHienThi VARCHAR(30) NULL;
GO

/* 1. Locate/create the two allowed top-level categories. */
DECLARE @MaDanhMucBienSo BIGINT = NULL;
DECLARE @MaDanhMucDoCo BIGINT = NULL;

SELECT TOP (1) @MaDanhMucBienSo = MaDanhMuc
FROM dbo.DANHMUCTAISAN
WHERE MaDanhMucCha IS NULL
  AND (TenDanhMuc = N'Biển số xe' OR DuongDan = 'bien-so-xe')
ORDER BY CASE WHEN DuongDan = 'bien-so-xe' THEN 0 ELSE 1 END, MaDanhMuc;

IF @MaDanhMucBienSo IS NULL
BEGIN
    INSERT INTO dbo.DANHMUCTAISAN
        (MaDanhMucCha, TenDanhMuc, DuongDan, DangHoatDong, TaoLuc, CapNhatLuc)
    VALUES
        (NULL, N'Biển số xe', 'bien-so-xe', 1, SYSUTCDATETIME(), SYSUTCDATETIME());

    SET @MaDanhMucBienSo = CONVERT(BIGINT, SCOPE_IDENTITY());
END;

SELECT TOP (1) @MaDanhMucDoCo = MaDanhMuc
FROM dbo.DANHMUCTAISAN
WHERE MaDanhMucCha IS NULL
  AND (TenDanhMuc = N'Đồ cổ' OR DuongDan = 'do-co')
ORDER BY CASE WHEN DuongDan = 'do-co' THEN 0 ELSE 1 END, MaDanhMuc;

IF @MaDanhMucDoCo IS NULL
BEGIN
    /* Reuse the old "Gốm sứ" root if it exists, preserving its existing asset links. */
    SELECT TOP (1) @MaDanhMucDoCo = MaDanhMuc
    FROM dbo.DANHMUCTAISAN
    WHERE MaDanhMucCha IS NULL
      AND (TenDanhMuc = N'Gốm sứ' OR DuongDan = 'gom-su')
    ORDER BY MaDanhMuc;

    IF @MaDanhMucDoCo IS NOT NULL
    BEGIN
        UPDATE dbo.DANHMUCTAISAN
        SET TenDanhMuc = N'Đồ cổ',
            DuongDan = 'do-co',
            DangHoatDong = 1,
            CapNhatLuc = SYSUTCDATETIME()
        WHERE MaDanhMuc = @MaDanhMucDoCo;
    END
    ELSE
    BEGIN
        INSERT INTO dbo.DANHMUCTAISAN
            (MaDanhMucCha, TenDanhMuc, DuongDan, DangHoatDong, TaoLuc, CapNhatLuc)
        VALUES
            (NULL, N'Đồ cổ', 'do-co', 1, SYSUTCDATETIME(), SYSUTCDATETIME());

        SET @MaDanhMucDoCo = CONVERT(BIGINT, SCOPE_IDENTITY());
    END;
END;

IF @MaDanhMucBienSo = @MaDanhMucDoCo
    THROW 51302, 'V13: The two root categories resolve to the same row.', 1;

/* If both old "Gốm sứ" and new "Đồ cổ" exist, keep the selected "Đồ cổ"
   row active; the old duplicate will be deactivated in the next step. */
UPDATE dbo.DANHMUCTAISAN
SET MaTienTo = NULL
WHERE MaTienTo IS NOT NULL;

UPDATE dbo.DANHMUCTAISAN
SET MaTienTo = '10',
    DangHoatDong = 1,
    CapNhatLuc = SYSUTCDATETIME()
WHERE MaDanhMuc = @MaDanhMucBienSo;

UPDATE dbo.DANHMUCTAISAN
SET MaTienTo = '20',
    DangHoatDong = 1,
    CapNhatLuc = SYSUTCDATETIME()
WHERE MaDanhMuc = @MaDanhMucDoCo;
GO

/* 2. Deactivate other category trees without deleting historical records. */
DECLARE @KeepBienSo BIGINT;
DECLARE @KeepDoCo BIGINT;

SELECT @KeepBienSo = MaDanhMuc
FROM dbo.DANHMUCTAISAN
WHERE MaDanhMucCha IS NULL AND MaTienTo = '10';

SELECT @KeepDoCo = MaDanhMuc
FROM dbo.DANHMUCTAISAN
WHERE MaDanhMucCha IS NULL AND MaTienTo = '20';

;WITH InactiveCategoryTree AS
(
    SELECT MaDanhMuc
    FROM dbo.DANHMUCTAISAN
    WHERE MaDanhMucCha IS NULL
      AND MaDanhMuc NOT IN (@KeepBienSo, @KeepDoCo)

    UNION ALL

    SELECT child.MaDanhMuc
    FROM dbo.DANHMUCTAISAN child
    INNER JOIN InactiveCategoryTree parent
        ON child.MaDanhMucCha = parent.MaDanhMuc
)
UPDATE category
SET DangHoatDong = 0,
    CapNhatLuc = SYSUTCDATETIME()
FROM dbo.DANHMUCTAISAN category
INNER JOIN InactiveCategoryTree inactive
    ON inactive.MaDanhMuc = category.MaDanhMuc
OPTION (MAXRECURSION 100);
GO

/* 3. Prefix is allowed only on a root category and must be two digits. */
IF NOT EXISTS
(
    SELECT 1 FROM sys.check_constraints
    WHERE name = N'CK_DANHMUCTAISAN_MaTienTo'
      AND parent_object_id = OBJECT_ID(N'dbo.DANHMUCTAISAN')
)
BEGIN
    ALTER TABLE dbo.DANHMUCTAISAN
    ADD CONSTRAINT CK_DANHMUCTAISAN_MaTienTo
    CHECK
    (
        MaTienTo IS NULL
        OR
        (
            MaDanhMucCha IS NULL
            AND LEN(MaTienTo) = 2
            AND MaTienTo NOT LIKE '%[^0-9]%'
        )
    );
END;

IF NOT EXISTS
(
    SELECT 1 FROM sys.indexes
    WHERE name = N'UX_DANHMUCTAISAN_MaTienTo'
      AND object_id = OBJECT_ID(N'dbo.DANHMUCTAISAN')
)
    CREATE UNIQUE INDEX UX_DANHMUCTAISAN_MaTienTo
        ON dbo.DANHMUCTAISAN(MaTienTo)
        WHERE MaTienTo IS NOT NULL;
GO

/* 4. Backfill display codes for existing assets.
      Assets in the two allowed category trees receive 10xxx/20xxx.
      Assets in retired category trees retain their rows with LEGACY-<MaTaiSan>. */
;WITH CategoryTree AS
(
    SELECT MaDanhMuc, MaTienTo
    FROM dbo.DANHMUCTAISAN
    WHERE MaDanhMucCha IS NULL

    UNION ALL

    SELECT child.MaDanhMuc, parent.MaTienTo
    FROM dbo.DANHMUCTAISAN child
    INNER JOIN CategoryTree parent
        ON child.MaDanhMucCha = parent.MaDanhMuc
),
NumberedAssets AS
(
    SELECT
        asset.MaTaiSan,
        tree.MaTienTo,
        ROW_NUMBER() OVER
            (PARTITION BY tree.MaTienTo ORDER BY asset.MaTaiSan) AS SoThuTu
    FROM dbo.TAISANDAUGIA asset
    INNER JOIN CategoryTree tree
        ON tree.MaDanhMuc = asset.MaDanhMuc
    WHERE asset.MaTaiSanHienThi IS NULL
      AND tree.MaTienTo IN ('10', '20')
)
UPDATE asset
SET MaTaiSanHienThi =
    numbered.MaTienTo
    + CASE
        WHEN numbered.SoThuTu < 1000
            THEN RIGHT('000' + CONVERT(VARCHAR(20), numbered.SoThuTu), 3)
        ELSE CONVERT(VARCHAR(20), numbered.SoThuTu)
      END
FROM dbo.TAISANDAUGIA asset
INNER JOIN NumberedAssets numbered
    ON numbered.MaTaiSan = asset.MaTaiSan
OPTION (MAXRECURSION 100);

UPDATE dbo.TAISANDAUGIA
SET MaTaiSanHienThi = 'LEGACY-' + CONVERT(VARCHAR(20), MaTaiSan)
WHERE MaTaiSanHienThi IS NULL;
GO

IF EXISTS
(
    SELECT 1
    FROM dbo.TAISANDAUGIA
    WHERE MaTaiSanHienThi IS NULL
)
    THROW 51303, 'V13: Could not backfill MaTaiSanHienThi for every asset.', 1;

ALTER TABLE dbo.TAISANDAUGIA
ALTER COLUMN MaTaiSanHienThi VARCHAR(30) NOT NULL;

IF NOT EXISTS
(
    SELECT 1 FROM sys.indexes
    WHERE name = N'UX_TAISANDAUGIA_MaTaiSanHienThi'
      AND object_id = OBJECT_ID(N'dbo.TAISANDAUGIA')
)
    CREATE UNIQUE INDEX UX_TAISANDAUGIA_MaTaiSanHienThi
        ON dbo.TAISANDAUGIA(MaTaiSanHienThi);
GO

/* 5. Counter table: atomic UPDATE prevents duplicate codes under concurrent requests. */
IF OBJECT_ID(N'dbo.BODEM_MATAISAN', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.BODEM_MATAISAN
    (
        MaTienTo VARCHAR(2) NOT NULL
            CONSTRAINT PK_BODEM_MATAISAN PRIMARY KEY,
        SoCuoiCung BIGINT NOT NULL,
        CapNhatLuc DATETIME2(3) NOT NULL
            CONSTRAINT DF_BODEM_MATAISAN_CapNhatLuc DEFAULT SYSUTCDATETIME(),
        CONSTRAINT CK_BODEM_MATAISAN_SoCuoiCung CHECK (SoCuoiCung >= 0)
    );
END;

;WITH Prefixes AS
(
    SELECT '10' AS MaTienTo
    UNION ALL
    SELECT '20'
),
CurrentMax AS
(
    SELECT
        p.MaTienTo,
        COALESCE
        (
            MAX(TRY_CONVERT(BIGINT, SUBSTRING(a.MaTaiSanHienThi, 3, 28))),
            0
        ) AS SoCuoiCung
    FROM Prefixes p
    LEFT JOIN dbo.TAISANDAUGIA a
        ON LEFT(a.MaTaiSanHienThi, 2) = p.MaTienTo
    GROUP BY p.MaTienTo
)
INSERT INTO dbo.BODEM_MATAISAN(MaTienTo, SoCuoiCung)
SELECT m.MaTienTo, m.SoCuoiCung
FROM CurrentMax m
WHERE NOT EXISTS
(
    SELECT 1
    FROM dbo.BODEM_MATAISAN currentCounter
    WHERE currentCounter.MaTienTo = m.MaTienTo
);

;WITH Prefixes AS
(
    SELECT '10' AS MaTienTo
    UNION ALL
    SELECT '20'
),
CurrentMax AS
(
    SELECT
        p.MaTienTo,
        COALESCE
        (
            MAX(TRY_CONVERT(BIGINT, SUBSTRING(a.MaTaiSanHienThi, 3, 28))),
            0
        ) AS SoCuoiCung
    FROM Prefixes p
    LEFT JOIN dbo.TAISANDAUGIA a
        ON LEFT(a.MaTaiSanHienThi, 2) = p.MaTienTo
    GROUP BY p.MaTienTo
)
UPDATE counter
SET SoCuoiCung = currentMax.SoCuoiCung,
    CapNhatLuc = SYSUTCDATETIME()
FROM dbo.BODEM_MATAISAN counter
INNER JOIN CurrentMax currentMax
    ON currentMax.MaTienTo = counter.MaTienTo
WHERE counter.SoCuoiCung < currentMax.SoCuoiCung;
GO

/* 6. Backend calls this procedure when creating a NEW asset.
      Pass the selected category (root or child); the root prefix is resolved here.
      Do not call this again when editing an existing draft. */
IF OBJECT_ID(N'dbo.usp_CapMaTaiSanHienThi', N'P') IS NOT NULL
    THROW 51304, 'V13: dbo.usp_CapMaTaiSanHienThi already exists; review before replacing it.', 1;
GO

CREATE PROCEDURE dbo.usp_CapMaTaiSanHienThi
    @MaDanhMuc BIGINT,
    @MaTaiSanHienThi VARCHAR(30) OUTPUT
AS
BEGIN
    SET NOCOUNT ON;

    DECLARE @MaTienTo VARCHAR(2);
    DECLARE @CoDanhMucNgung BIT = 0;
    DECLARE @SoThuTu BIGINT;
    DECLARE @NextValue TABLE (SoCuoiCung BIGINT NOT NULL);

    ;WITH Ancestors AS
    (
        SELECT MaDanhMuc, MaDanhMucCha, MaTienTo, DangHoatDong
        FROM dbo.DANHMUCTAISAN
        WHERE MaDanhMuc = @MaDanhMuc

        UNION ALL

        SELECT parent.MaDanhMuc,
               parent.MaDanhMucCha,
               parent.MaTienTo,
               parent.DangHoatDong
        FROM dbo.DANHMUCTAISAN parent
        INNER JOIN Ancestors child
            ON child.MaDanhMucCha = parent.MaDanhMuc
    )
    SELECT
        @MaTienTo = MAX(CASE WHEN MaDanhMucCha IS NULL THEN MaTienTo END),
        @CoDanhMucNgung = MAX(CASE WHEN DangHoatDong = 0 THEN 1 ELSE 0 END)
    FROM Ancestors
    OPTION (MAXRECURSION 100);

    IF @MaTienTo IS NULL
    BEGIN
        ;THROW 51305, 'Danh muc khong hop le hoac chua duoc gan tien to ma tai san.', 1;
    END;

    IF @CoDanhMucNgung = 1
    BEGIN
        ;THROW 51306, 'Danh muc hoac danh muc cha dang ngung hoat dong.', 1;
    END;

    UPDATE dbo.BODEM_MATAISAN WITH (UPDLOCK, ROWLOCK)
    SET SoCuoiCung = SoCuoiCung + 1,
        CapNhatLuc = SYSUTCDATETIME()
    OUTPUT inserted.SoCuoiCung INTO @NextValue(SoCuoiCung)
    WHERE MaTienTo = @MaTienTo;

    IF @@ROWCOUNT = 0
    BEGIN
        ;THROW 51307, 'Khong tim thay bo dem cho tien to danh muc.', 1;
    END;

    SELECT @SoThuTu = SoCuoiCung
    FROM @NextValue;

    SET @MaTaiSanHienThi =
        @MaTienTo
        + CASE
            WHEN @SoThuTu < 1000
                THEN RIGHT('000' + CONVERT(VARCHAR(20), @SoThuTu), 3)
            ELSE CONVERT(VARCHAR(20), @SoThuTu)
          END;
END;
GO
