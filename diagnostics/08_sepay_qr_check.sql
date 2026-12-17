USE HueBid;
GO

-- Recent QR top-up requests. REVIEW means manual reconciliation is required.
SELECT TOP (50)
    g.MaGiaoDichThanhToan,
    v.MaNguoiDung,
    g.SoTien,
    g.TrangThai,
    g.PhuongThucTT,
    g.MaNoiDungChuyenKhoan,
    g.MaGiaoDichCong,
    g.NgayTao,
    g.NgayHetHan,
    g.NgayThanhToan,
    g.GhiChu
FROM dbo.GIAODICHTHANHTOAN g
JOIN dbo.VIDIENTU v ON v.MaVi=g.MaVi
WHERE g.LoaiGiaoDich='TOPUP' AND g.PhuongThucTT='QR'
ORDER BY g.MaGiaoDichThanhToan DESC;
GO

-- Recent SePay webhook events and processing outcomes.
SELECT TOP (100)
    MaSuKien,
    ProviderTransactionId,
    MaGiaoDichThanhToan,
    MaNoiDungChuyenKhoan,
    TransferType,
    TransferAmount,
    TrangThai,
    LyDoXuLy,
    NgayNhan,
    NgayXuLy
FROM dbo.SEPAY_WEBHOOK_EVENT
ORDER BY MaSuKien DESC;
GO

-- Ledger proof: each credited top-up must have exactly one TOPUP ledger row.
SELECT
    g.MaGiaoDichThanhToan,
    g.MaGiaoDichCong,
    g.SoTien,
    g.TrangThai,
    COUNT(l.MaSoGiaoDich) AS SoDongLedgerTOPUP
FROM dbo.GIAODICHTHANHTOAN g
LEFT JOIN dbo.SOGIAODICHVI l
    ON l.MaGiaoDichThanhToan=g.MaGiaoDichThanhToan
   AND l.LoaiGiaoDich='TOPUP'
WHERE g.LoaiGiaoDich='TOPUP' AND g.PhuongThucTT='QR'
GROUP BY g.MaGiaoDichThanhToan,g.MaGiaoDichCong,g.SoTien,g.TrangThai
ORDER BY g.MaGiaoDichThanhToan DESC;
GO
