USE HueBid;
GO
-- CHI DOC: chay sau khi Flyway V1-V11 da chay tren database DEV.
-- 1. So du bi khoa phai khop cac khoan coc ACTIVE.
SELECT v.MaVi, v.MaNguoiDung, v.SoDuBiKhoa,
       COALESCE(SUM(CASE WHEN h.TrangThai='ACTIVE' THEN h.SoTienDatCoc ELSE 0 END),0) AS TongCocActive
FROM dbo.VIDIENTU v
LEFT JOIN dbo.KHOANKHOATIENCOC h ON h.MaVi=v.MaVi
GROUP BY v.MaVi,v.MaNguoiDung,v.SoDuBiKhoa
HAVING v.SoDuBiKhoa <> COALESCE(SUM(CASE WHEN h.TrangThai='ACTIVE' THEN h.SoTienDatCoc ELSE 0 END),0);
-- 2. Don hang khong can bang giua gia, coc va tien con lai.
SELECT MaDonHang,GiaTrung,TienCoc,SoTienConLai
FROM dbo.DONHANG
WHERE GiaTrung <> TienCoc + SoTienConLai;
-- 3. Phien co gia cao nhat nhung luot cao nhat khong khop.
SELECT p.MaPhien,p.GiaHienTai,p.MaNguoiThang,p.MaLuotGiaCaoNhat,
       l.MaNguoiDung AS Bidder,l.GiaDat AS BidAmount
FROM dbo.PHIENDAUGIA p
LEFT JOIN dbo.LUOTDATGIA l ON l.MaLuotGia=p.MaLuotGiaCaoNhat
WHERE p.MaLuotGiaCaoNhat IS NOT NULL AND (
  l.MaLuotGia IS NULL OR l.GiaDat<>p.GiaHienTai OR l.MaNguoiDung<>p.MaNguoiThang);
-- 4. Tai lieu so huu tuyet doi khong cong khai.
SELECT MaTepTaiSan,MaTaiSan,LoaiTep,CongKhai
FROM dbo.TEPTAISAN
WHERE LoaiTep IN('DOCUMENT','APPRAISAL') AND CongKhai=1;
-- 5. Yeu cau APPROVED ma tai san chua cong khai.
SELECT y.MaYeuCau,y.MaTaiSan,y.TrangThaiYeuCau,t.CongKhai
FROM dbo.YEUCAUDAUGIA y
JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
WHERE y.TrangThaiYeuCau='APPROVED' AND t.CongKhai=0;
