-- HueBid: chẩn đoán cấu trúc tìm kiếm, chỉ SELECT metadata; KHÔNG sửa dữ liệu.
USE HueBid;
GO
SELECT t.name AS TenBang, c.name AS TenCot, ty.name AS KieuDuLieu
FROM sys.tables t
JOIN sys.schemas s ON s.schema_id=t.schema_id
JOIN sys.columns c ON c.object_id=t.object_id
JOIN sys.types ty ON ty.user_type_id=c.user_type_id
WHERE s.name='dbo' AND t.name IN ('TAISANDAUGIA','YEUCAUDAUGIA','DANHMUCTAISAN','PHIENDAUGIA')
  AND c.name IN ('MaTaiSan','TenTaiSan','MaDanhMuc','TinhTrangTaiSan','DiaDiemTaiSan',
                 'CongKhai','MaYeuCau','TrangThaiYeuCau','GiaKhoiDiem','BuocGia',
                 'DangHoatDong','MaPhien','TrangThai','ThoiGianBatDau')
ORDER BY t.name,c.column_id;
GO
