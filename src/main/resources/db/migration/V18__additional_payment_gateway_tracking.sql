-- PAY-UC01 (SRS V2.0): trace provider transaction IDs for VNPay / MoMo.
-- No data migration, no balance modifications, idempotent when applying to an existing database.
IF COL_LENGTH(N'dbo.GIAODICHTHANHTOAN', N'MaGiaoDichNhaCungCap') IS NULL
BEGIN
    ALTER TABLE dbo.GIAODICHTHANHTOAN ADD MaGiaoDichNhaCungCap VARCHAR(150) NULL;
END;
GO
IF NOT EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID(N'dbo.GIAODICHTHANHTOAN')
              AND name=N'UX_GDT_GatewayProviderTxn')
BEGIN
    EXEC sys.sp_executesql N'CREATE UNIQUE INDEX UX_GDT_GatewayProviderTxn
        ON dbo.GIAODICHTHANHTOAN(PhuongThucTT,MaGiaoDichNhaCungCap)
        WHERE MaGiaoDichNhaCungCap IS NOT NULL;';
END;
GO
