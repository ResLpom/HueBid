USE HueBid;
GO

SELECT DB_NAME() AS DatabaseDangKetNoi, @@SERVERNAME AS SQLServer;
GO

IF OBJECT_ID('dbo.NGUOIDUNG', 'U') IS NULL
    THROW 51100, 'HueBid is missing dbo.NGUOIDUNG. Stop before starting the application.', 1;

IF OBJECT_ID('dbo.FLYWAY_SCHEMA_HISTORY', 'U') IS NOT NULL
BEGIN
    SELECT installed_rank, version, description, success, installed_on
    FROM dbo.FLYWAY_SCHEMA_HISTORY
    ORDER BY installed_rank;
END
ELSE IF OBJECT_ID('dbo.flyway_schema_history', 'U') IS NOT NULL
BEGIN
    SELECT installed_rank, version, description, success, installed_on
    FROM dbo.flyway_schema_history
    ORDER BY installed_rank;
END
ELSE
BEGIN
    PRINT N'Không tìm thấy Flyway schema history. Cần kiểm tra cấu hình quản lý migration trước khi khởi động.';
END;
GO

SELECT COUNT(*) AS TongTaiKhoan FROM dbo.NGUOIDUNG;
GO
