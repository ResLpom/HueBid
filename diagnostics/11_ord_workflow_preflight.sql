/*
  ORD preflight — READ ONLY.
  Run this script in the HueBid database before testing order screens.
*/
SELECT DB_NAME() AS DatabaseName, SYSUTCDATETIME() AS CheckedAtUtc;

SELECT N'DONHANG' AS TableName, COUNT_BIG(*) AS RecordCount FROM dbo.DONHANG
UNION ALL SELECT N'VANCHUYEN', COUNT_BIG(*) FROM dbo.VANCHUYEN
UNION ALL SELECT N'TRANHCHAP', COUNT_BIG(*) FROM dbo.TRANHCHAP
UNION ALL SELECT N'DANHGIAGIAODICH', COUNT_BIG(*) FROM dbo.DANHGIAGIAODICH
UNION ALL SELECT N'GIAODICHTHANHTOAN', COUNT_BIG(*) FROM dbo.GIAODICHTHANHTOAN;

SELECT o.MaDonHang,o.MaPhien,o.MaTaiSan,t.TenTaiSan,
       o.TrangThaiDonHang,o.TrangThaiThanhToan,o.GiaTrung,
       o.TienCoc,o.SoTienConLai,o.HanThanhToan,o.NgayTao,
       buyer.MaNguoiDung AS MaNguoiMua,buyer.SoDienThoai AS SDTNguoiMua,
       seller.MaNguoiDung AS MaNguoiBan,seller.SoDienThoai AS SDTNguoiBan,
       (SELECT COUNT_BIG(*) FROM dbo.TEPTAISAN f
        WHERE f.MaTaiSan=o.MaTaiSan AND f.CongKhai=1 AND f.LoaiTep='IMAGE') AS SoAnhCongKhai
FROM dbo.DONHANG o
JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=o.MaTaiSan
JOIN dbo.NGUOIDUNG buyer ON buyer.MaNguoiDung=o.MaNguoiMua
JOIN dbo.NGUOIDUNG seller ON seller.MaNguoiDung=o.MaNguoiBan
ORDER BY o.MaDonHang DESC;

SELECT d.MaTranhChap,d.MaDonHang,d.LoaiTranhChap,d.TrangThai,d.NgayTao,
       COUNT_BIG(e.MaBangChungTranhChap) AS SoBangChung
FROM dbo.TRANHCHAP d
LEFT JOIN dbo.BANGCHUNGTRANHCHAP e ON e.MaTranhChap=d.MaTranhChap
GROUP BY d.MaTranhChap,d.MaDonHang,d.LoaiTranhChap,d.TrangThai,d.NgayTao
ORDER BY d.MaTranhChap DESC;
