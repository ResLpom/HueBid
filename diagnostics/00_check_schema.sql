USE HueBid;
GO
-- Read-only verification of expected table presence, Flyway versions and sample data.
SELECT name AS TableName FROM sys.tables
WHERE name IN ('NGUOIDUNG','VAITRO','VAITRONGUOIDUNG','XACMINHEKYC',
  'TAISANDAUGIA','TEPTAISAN','YEUCAUDAUGIA','LICHSUKIEMDUYET',
  'PHIENDAUGIA','LUOTDATGIA','DATGIATUDONG','DANGKYTHAMGIADAUGIA',
  'VIDIENTU','KHOANKHOATIENCOC','GIAODICHTHANHTOAN','SOGIAODICHVI',
  'DONHANG','VANCHUYEN','TRANHCHAP','DANHGIAGIAODICH','THONGBAO')
ORDER BY name;
IF OBJECT_ID('dbo.flyway_schema_history','U') IS NOT NULL
    SELECT installed_rank,version,description,success FROM dbo.flyway_schema_history ORDER BY installed_rank;
IF OBJECT_ID('dbo.PHIENDAUGIA','U') IS NOT NULL
    SELECT COL_LENGTH('dbo.PHIENDAUGIA','TamDungLuc') AS AucPauseColumnBytes;
