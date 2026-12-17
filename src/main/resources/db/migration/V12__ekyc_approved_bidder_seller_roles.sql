/* HueBid V12: one-time backfill for accounts already approved by ADMIN.
   Future approvals assign roles atomically in EkycAdminReviewService.
   SQL Server 2014+. Keep existing Flyway V1-V11 unchanged. */
IF NOT EXISTS (SELECT 1 FROM dbo.VAITRO WHERE TenVaiTro='BIDDER' AND DangHoatDong=1)
   OR NOT EXISTS (SELECT 1 FROM dbo.VAITRO WHERE TenVaiTro='SELLER' AND DangHoatDong=1)
BEGIN
    THROW 51012, 'BIDDER/SELLER role is missing or inactive; cannot backfill', 1;
END;
GO

/* Grant both roles to ACTIVE, eKYC APPROVED non-ADMIN accounts only.
   No update/delete to existing role assignments. MaNguoiGan is NULL for
   historical backfill because its original granting actor is unknown. */
INSERT INTO dbo.VAITRONGUOIDUNG(MaNguoiDung,MaVaiTro,MaNguoiGan,NgayGan)
SELECT u.MaNguoiDung, r.MaVaiTro, NULL, SYSUTCDATETIME()
FROM dbo.NGUOIDUNG u
CROSS JOIN dbo.VAITRO r
WHERE u.TrangThaiTaiKhoan='ACTIVE'
  AND r.TenVaiTro IN ('BIDDER','SELLER')
  AND r.DangHoatDong=1
  AND EXISTS (
      SELECT 1 FROM dbo.XACMINHEKYC e
      WHERE e.MaNguoiDung=u.MaNguoiDung AND e.TrangThai='APPROVED'
  )
  AND NOT EXISTS (
      SELECT 1 FROM dbo.VAITRONGUOIDUNG ar
      JOIN dbo.VAITRO adminRole ON adminRole.MaVaiTro=ar.MaVaiTro
      WHERE ar.MaNguoiDung=u.MaNguoiDung
        AND adminRole.TenVaiTro='ADMIN' AND adminRole.DangHoatDong=1
  )
  AND NOT EXISTS (
      SELECT 1 FROM dbo.VAITRONGUOIDUNG assigned
      WHERE assigned.MaNguoiDung=u.MaNguoiDung AND assigned.MaVaiTro=r.MaVaiTro
  );
GO
