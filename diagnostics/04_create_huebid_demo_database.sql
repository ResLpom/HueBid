/*
  HueBid local eKYC mock only.
  Creates a SEPARATE database. Does not modify the real HueBid database.
  Run in SSMS using an account allowed to CREATE DATABASE.
*/
USE master;
GO

IF DB_ID(N'HueBidDemo') IS NULL
BEGIN
    CREATE DATABASE [HueBidDemo];
    PRINT N'Đã tạo database HueBidDemo.';
END
ELSE
BEGIN
    PRINT N'Database HueBidDemo đã tồn tại; không thay đổi dữ liệu.';
END;
GO

SELECT name, state_desc, create_date
FROM sys.databases
WHERE name = N'HueBidDemo';
GO
