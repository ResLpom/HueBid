/* HueBid ORD V17 - compatible with SQL Server 2014. Never modify older Flyway migrations. */
IF COL_LENGTH(N'dbo.DONHANG', N'TrangThaiTruocTranhChap') IS NULL
  ALTER TABLE dbo.DONHANG ADD TrangThaiTruocTranhChap VARCHAR(30) NULL;
IF COL_LENGTH(N'dbo.DONHANG', N'NgayNhanHang') IS NULL
  ALTER TABLE dbo.DONHANG ADD NgayNhanHang DATETIME2(3) NULL;
IF COL_LENGTH(N'dbo.DONHANG', N'NgayHoanTat') IS NULL
  ALTER TABLE dbo.DONHANG ADD NgayHoanTat DATETIME2(3) NULL;
IF COL_LENGTH(N'dbo.DONHANG', N'TrangThaiGiaiNgan') IS NULL
  ALTER TABLE dbo.DONHANG ADD TrangThaiGiaiNgan VARCHAR(30) NOT NULL
    CONSTRAINT DF_DONHANG_GiaiNgan DEFAULT 'PENDING' WITH VALUES;
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name=N'IX_DONHANG_StatusLifecycle'
               AND object_id=OBJECT_ID(N'dbo.DONHANG'))
  EXEC(N'CREATE INDEX IX_DONHANG_StatusLifecycle ON dbo.DONHANG(TrangThaiDonHang,HanThanhToan,NgayNhanHang)');
IF COL_LENGTH(N'dbo.DONHANG', N'NgayThongBaoQuaHan') IS NULL
  ALTER TABLE dbo.DONHANG ADD NgayThongBaoQuaHan DATETIME2(3) NULL;
/* Reuse existing delivery timestamps for orders finished before this migration. */
EXEC(N'UPDATE o SET NgayNhanHang=COALESCE((SELECT MAX(v.NgayGiaoThucTe)
               FROM dbo.VANCHUYEN v WHERE v.MaDonHang=o.MaDonHang),o.NgayCapNhat)
FROM dbo.DONHANG o WHERE o.TrangThaiDonHang=''DELIVERED'' AND o.NgayNhanHang IS NULL');
