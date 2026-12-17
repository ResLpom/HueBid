/*
===============================================================================
HUEBID - PAY V15: SEPAY QR BANK TRANSFER
Database compatibility: Microsoft SQL Server 2014 (12.x)

Purpose:
  1. Add QR payment-code and payment lifecycle columns to GIAODICHTHANHTOAN.
  2. Enforce uniqueness/idempotency for QR payments and TOPUP ledger entries.
  3. Store verified SePay webhook events for audit and duplicate protection.

Safety:
  - Does not update existing wallet balances, payment rows, or ledger rows.
  - Stops if existing data violates the uniqueness rules required by QR payment.
  - Uses application-side JSON parsing/validation. SQL Server 2014 does NOT
    support ISJSON; therefore this migration intentionally has no ISJSON check.
  - All index DDL is executed dynamically so SQL Server compiles it only after
    the new columns/table have been created.
  - No GO batch separators: this file is intended to be run by Flyway.

Prerequisite:
  PAY V8 must have created dbo.GIAODICHTHANHTOAN and dbo.SOGIAODICHVI.
===============================================================================
*/

SET NOCOUNT ON;

-------------------------------------------------------------------------------
-- 1. Validate the PAY core schema before making changes
-------------------------------------------------------------------------------

IF OBJECT_ID(N'dbo.GIAODICHTHANHTOAN', N'U') IS NULL
BEGIN
    ;THROW 52015, 'PAY V15 prerequisite missing: dbo.GIAODICHTHANHTOAN (PAY V8).', 1;
END;

IF OBJECT_ID(N'dbo.SOGIAODICHVI', N'U') IS NULL
BEGIN
    ;THROW 52016, 'PAY V15 prerequisite missing: dbo.SOGIAODICHVI (PAY V8).', 1;
END;

IF COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'MaGiaoDichThanhToan') IS NULL
   OR COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'MaVi') IS NULL
   OR COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'LoaiGiaoDich') IS NULL
   OR COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'TrangThai') IS NULL
   OR COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'PhuongThucTT') IS NULL
   OR COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'MaGiaoDichCong') IS NULL
   OR COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'NgayTao') IS NULL
BEGIN
    ;THROW 52017, 'PAY V15 prerequisite mismatch: required columns are missing from dbo.GIAODICHTHANHTOAN.', 1;
END;

IF COL_LENGTH(N'dbo.SOGIAODICHVI', N'MaGiaoDichThanhToan') IS NULL
   OR COL_LENGTH(N'dbo.SOGIAODICHVI', N'LoaiGiaoDich') IS NULL
BEGIN
    ;THROW 52018, 'PAY V15 prerequisite mismatch: required columns are missing from dbo.SOGIAODICHVI.', 1;
END;

-------------------------------------------------------------------------------
-- 2. Add the QR payment columns
--    Execute ALTER TABLE dynamically to keep each DDL statement isolated.
-------------------------------------------------------------------------------

IF COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'MaNoiDungChuyenKhoan') IS NULL
BEGIN
    EXEC sys.sp_executesql
        N'ALTER TABLE dbo.GIAODICHTHANHTOAN
          ADD MaNoiDungChuyenKhoan VARCHAR(32) NULL;';
END;

IF COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'NgayHetHan') IS NULL
BEGIN
    EXEC sys.sp_executesql
        N'ALTER TABLE dbo.GIAODICHTHANHTOAN
          ADD NgayHetHan DATETIME2(3) NULL;';
END;

IF COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'NgayThanhToan') IS NULL
BEGIN
    EXEC sys.sp_executesql
        N'ALTER TABLE dbo.GIAODICHTHANHTOAN
          ADD NgayThanhToan DATETIME2(3) NULL;';
END;

IF COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'MaNoiDungChuyenKhoan') IS NULL
   OR COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'NgayHetHan') IS NULL
   OR COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'NgayThanhToan') IS NULL
BEGIN
    ;THROW 52019, 'PAY V15 could not create all QR payment columns.', 1;
END;

-------------------------------------------------------------------------------
-- 3. Check existing data before creating unique indexes
--    Do not silently delete or rewrite conflicting business records.
-------------------------------------------------------------------------------

IF EXISTS
(
    SELECT MaGiaoDichCong
    FROM dbo.GIAODICHTHANHTOAN
    WHERE MaGiaoDichCong IS NOT NULL
    GROUP BY MaGiaoDichCong
    HAVING COUNT_BIG(*) > 1
)
BEGIN
    ;THROW 52020, 'PAY V15 stopped: duplicate MaGiaoDichCong values exist in dbo.GIAODICHTHANHTOAN.', 1;
END;

IF EXISTS
(
    SELECT 1
    FROM dbo.GIAODICHTHANHTOAN
    WHERE LoaiGiaoDich = 'TOPUP'
      AND PhuongThucTT = 'QR'
      AND TrangThai = 'PENDING'
      AND MaVi IS NULL
)
BEGIN
    ;THROW 52021, 'PAY V15 stopped: a PENDING QR TOPUP has no MaVi.', 1;
END;

IF EXISTS
(
    SELECT MaVi
    FROM dbo.GIAODICHTHANHTOAN
    WHERE LoaiGiaoDich = 'TOPUP'
      AND PhuongThucTT = 'QR'
      AND TrangThai = 'PENDING'
    GROUP BY MaVi
    HAVING COUNT_BIG(*) > 1
)
BEGIN
    ;THROW 52022, 'PAY V15 stopped: a wallet has more than one PENDING QR TOPUP. Reconcile these rows before migration.', 1;
END;

IF EXISTS
(
    SELECT MaGiaoDichThanhToan
    FROM dbo.SOGIAODICHVI
    WHERE MaGiaoDichThanhToan IS NOT NULL
      AND LoaiGiaoDich = 'TOPUP'
    GROUP BY MaGiaoDichThanhToan
    HAVING COUNT_BIG(*) > 1
)
BEGIN
    ;THROW 52023, 'PAY V15 stopped: duplicate TOPUP ledger rows exist for the same payment.', 1;
END;

-- MaNoiDungChuyenKhoan is a newly-added column. Check it dynamically so SQL
-- Server 2014 does not try to bind the column before ALTER TABLE has executed.
EXEC sys.sp_executesql N'
IF EXISTS
(
    SELECT MaNoiDungChuyenKhoan
    FROM dbo.GIAODICHTHANHTOAN
    WHERE MaNoiDungChuyenKhoan IS NOT NULL
    GROUP BY MaNoiDungChuyenKhoan
    HAVING COUNT_BIG(*) > 1
)
BEGIN
    ;THROW 52024, ''PAY V15 stopped: duplicate MaNoiDungChuyenKhoan values exist.'', 1;
END;
';

-------------------------------------------------------------------------------
-- 4. Create payment and ledger indexes
--    Dynamic SQL avoids SQL Server 2014 compile-time column binding problems.
-------------------------------------------------------------------------------

IF NOT EXISTS
(
    SELECT 1
    FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.GIAODICHTHANHTOAN')
      AND name = N'UX_GDT_MaNoiDungChuyenKhoan'
)
BEGIN
    EXEC sys.sp_executesql N'
        CREATE UNIQUE INDEX UX_GDT_MaNoiDungChuyenKhoan
        ON dbo.GIAODICHTHANHTOAN(MaNoiDungChuyenKhoan)
        WHERE MaNoiDungChuyenKhoan IS NOT NULL;';
END;

IF NOT EXISTS
(
    SELECT 1
    FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.GIAODICHTHANHTOAN')
      AND name = N'UX_GDT_MaGiaoDichCong'
)
BEGIN
    EXEC sys.sp_executesql N'
        CREATE UNIQUE INDEX UX_GDT_MaGiaoDichCong
        ON dbo.GIAODICHTHANHTOAN(MaGiaoDichCong)
        WHERE MaGiaoDichCong IS NOT NULL;';
END;

IF NOT EXISTS
(
    SELECT 1
    FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.GIAODICHTHANHTOAN')
      AND name = N'UX_GDT_OneActiveQrTopUpPerWallet'
)
BEGIN
    EXEC sys.sp_executesql N'
        CREATE UNIQUE INDEX UX_GDT_OneActiveQrTopUpPerWallet
        ON dbo.GIAODICHTHANHTOAN(MaVi)
        WHERE LoaiGiaoDich = ''TOPUP''
          AND PhuongThucTT = ''QR''
          AND TrangThai = ''PENDING'';';
END;

IF NOT EXISTS
(
    SELECT 1
    FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.GIAODICHTHANHTOAN')
      AND name = N'IX_GDT_WalletTopUpStatus'
)
BEGIN
    EXEC sys.sp_executesql N'
        CREATE INDEX IX_GDT_WalletTopUpStatus
        ON dbo.GIAODICHTHANHTOAN
           (MaVi, LoaiGiaoDich, PhuongThucTT, TrangThai, NgayTao DESC);';
END;

IF NOT EXISTS
(
    SELECT 1
    FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.SOGIAODICHVI')
      AND name = N'UX_SOGIAODICHVI_TopUpPayment'
)
BEGIN
    EXEC sys.sp_executesql N'
        CREATE UNIQUE INDEX UX_SOGIAODICHVI_TopUpPayment
        ON dbo.SOGIAODICHVI(MaGiaoDichThanhToan)
        WHERE MaGiaoDichThanhToan IS NOT NULL
          AND LoaiGiaoDich = ''TOPUP'';';
END;

-------------------------------------------------------------------------------
-- 5. Create the SePay webhook audit table
-------------------------------------------------------------------------------

IF OBJECT_ID(N'dbo.SEPAY_WEBHOOK_EVENT', N'U') IS NULL
BEGIN
    EXEC sys.sp_executesql N'
        CREATE TABLE dbo.SEPAY_WEBHOOK_EVENT
        (
            MaSuKien BIGINT IDENTITY(1,1) NOT NULL
                CONSTRAINT PK_SEPAY_WEBHOOK_EVENT PRIMARY KEY,

            ProviderTransactionId VARCHAR(100) NOT NULL,
            MaGiaoDichThanhToan BIGINT NULL,
            MaNoiDungChuyenKhoan VARCHAR(32) NULL,

            TransferType VARCHAR(10) NULL,
            AccountNumber VARCHAR(50) NULL,
            TransferAmount DECIMAL(19,4) NULL,
            ReferenceCode VARCHAR(100) NULL,

            PayloadJson NVARCHAR(MAX) NOT NULL,

            TrangThai VARCHAR(30) NOT NULL
                CONSTRAINT DF_SEPAY_EVENT_Status DEFAULT ''RECEIVED'',

            LyDoXuLy NVARCHAR(300) NULL,

            NgayNhan DATETIME2(3) NOT NULL
                CONSTRAINT DF_SEPAY_EVENT_Received DEFAULT SYSUTCDATETIME(),

            NgayXuLy DATETIME2(3) NULL,

            CONSTRAINT FK_SEPAY_EVENT_Payment
                FOREIGN KEY (MaGiaoDichThanhToan)
                REFERENCES dbo.GIAODICHTHANHTOAN(MaGiaoDichThanhToan),

            CONSTRAINT CK_SEPAY_EVENT_Amount
                CHECK (TransferAmount IS NULL OR TransferAmount >= 0),

            CONSTRAINT CK_SEPAY_EVENT_Status
                CHECK (TrangThai IN
                (
                    ''RECEIVED'',
                    ''PAID'',
                    ''UNMATCHED'',
                    ''WRONG_ACCOUNT'',
                    ''IGNORED_OUT'',
                    ''DUPLICATE_CODE'',
                    ''AMOUNT_MISMATCH'',
                    ''LATE_PAYMENT'',
                    ''WALLET_UNAVAILABLE''
                ))
        );';
END;

-------------------------------------------------------------------------------
-- 6. Validate webhook table structure and enforce event idempotency
-------------------------------------------------------------------------------

IF COL_LENGTH(N'dbo.SEPAY_WEBHOOK_EVENT', N'ProviderTransactionId') IS NULL
   OR COL_LENGTH(N'dbo.SEPAY_WEBHOOK_EVENT', N'MaGiaoDichThanhToan') IS NULL
   OR COL_LENGTH(N'dbo.SEPAY_WEBHOOK_EVENT', N'MaNoiDungChuyenKhoan') IS NULL
   OR COL_LENGTH(N'dbo.SEPAY_WEBHOOK_EVENT', N'TransferType') IS NULL
   OR COL_LENGTH(N'dbo.SEPAY_WEBHOOK_EVENT', N'AccountNumber') IS NULL
   OR COL_LENGTH(N'dbo.SEPAY_WEBHOOK_EVENT', N'TransferAmount') IS NULL
   OR COL_LENGTH(N'dbo.SEPAY_WEBHOOK_EVENT', N'ReferenceCode') IS NULL
   OR COL_LENGTH(N'dbo.SEPAY_WEBHOOK_EVENT', N'PayloadJson') IS NULL
   OR COL_LENGTH(N'dbo.SEPAY_WEBHOOK_EVENT', N'TrangThai') IS NULL
   OR COL_LENGTH(N'dbo.SEPAY_WEBHOOK_EVENT', N'LyDoXuLy') IS NULL
   OR COL_LENGTH(N'dbo.SEPAY_WEBHOOK_EVENT', N'NgayNhan') IS NULL
   OR COL_LENGTH(N'dbo.SEPAY_WEBHOOK_EVENT', N'NgayXuLy') IS NULL
BEGIN
    ;THROW 52025, 'PAY V15 stopped: dbo.SEPAY_WEBHOOK_EVENT exists but its schema is incomplete.', 1;
END;

IF EXISTS
(
    SELECT ProviderTransactionId
    FROM dbo.SEPAY_WEBHOOK_EVENT
    GROUP BY ProviderTransactionId
    HAVING COUNT_BIG(*) > 1
)
BEGIN
    ;THROW 52026, 'PAY V15 stopped: duplicate ProviderTransactionId values exist in dbo.SEPAY_WEBHOOK_EVENT.', 1;
END;

IF NOT EXISTS
(
    SELECT 1
    FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.SEPAY_WEBHOOK_EVENT')
      AND name = N'UQ_SEPAY_EVENT_ProviderTransaction'
)
BEGIN
    EXEC sys.sp_executesql N'
        CREATE UNIQUE INDEX UQ_SEPAY_EVENT_ProviderTransaction
        ON dbo.SEPAY_WEBHOOK_EVENT(ProviderTransactionId);';
END;

IF NOT EXISTS
(
    SELECT 1
    FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.SEPAY_WEBHOOK_EVENT')
      AND name = N'IX_SEPAY_EVENT_Payment'
)
BEGIN
    EXEC sys.sp_executesql N'
        CREATE INDEX IX_SEPAY_EVENT_Payment
        ON dbo.SEPAY_WEBHOOK_EVENT(MaGiaoDichThanhToan, NgayNhan DESC);';
END;

-------------------------------------------------------------------------------
-- 7. Ensure audit constraints exist if the table pre-dated this migration
-------------------------------------------------------------------------------

IF NOT EXISTS
(
    SELECT 1
    FROM sys.foreign_keys
    WHERE parent_object_id = OBJECT_ID(N'dbo.SEPAY_WEBHOOK_EVENT')
      AND name = N'FK_SEPAY_EVENT_Payment'
)
BEGIN
    EXEC sys.sp_executesql N'
        ALTER TABLE dbo.SEPAY_WEBHOOK_EVENT WITH CHECK
        ADD CONSTRAINT FK_SEPAY_EVENT_Payment
        FOREIGN KEY (MaGiaoDichThanhToan)
        REFERENCES dbo.GIAODICHTHANHTOAN(MaGiaoDichThanhToan);';
END;

IF NOT EXISTS
(
    SELECT 1
    FROM sys.check_constraints
    WHERE parent_object_id = OBJECT_ID(N'dbo.SEPAY_WEBHOOK_EVENT')
      AND name = N'CK_SEPAY_EVENT_Amount'
)
BEGIN
    EXEC sys.sp_executesql N'
        ALTER TABLE dbo.SEPAY_WEBHOOK_EVENT WITH CHECK
        ADD CONSTRAINT CK_SEPAY_EVENT_Amount
        CHECK (TransferAmount IS NULL OR TransferAmount >= 0);';
END;

IF NOT EXISTS
(
    SELECT 1
    FROM sys.check_constraints
    WHERE parent_object_id = OBJECT_ID(N'dbo.SEPAY_WEBHOOK_EVENT')
      AND name = N'CK_SEPAY_EVENT_Status'
)
BEGIN
    EXEC sys.sp_executesql N'
        ALTER TABLE dbo.SEPAY_WEBHOOK_EVENT WITH CHECK
        ADD CONSTRAINT CK_SEPAY_EVENT_Status
        CHECK (TrangThai IN
        (
            ''RECEIVED'',
            ''PAID'',
            ''UNMATCHED'',
            ''WRONG_ACCOUNT'',
            ''IGNORED_OUT'',
            ''DUPLICATE_CODE'',
            ''AMOUNT_MISMATCH'',
            ''LATE_PAYMENT'',
            ''WALLET_UNAVAILABLE''
        ));';
END;

-------------------------------------------------------------------------------
-- END PAY V15
-------------------------------------------------------------------------------
