/*
  HUEBID - KIEM TRA DANG NHAP EMAIL / SO DIEN THOAI (READ-ONLY)
  1. Chon dung database dang ket noi trong application.yml / bien moi truong.
  2. Thay @Email va @Phone bang THONG TIN CUA CUNG MOT TAI KHOAN.
  3. KHONG sua/xoa du lieu. Khong tra password hash, OTP, JWT.
*/
SET NOCOUNT ON;
DECLARE @Email VARCHAR(255) = 'email_da_dang_ky@example.com';
DECLARE @Phone VARCHAR(20) = '0xxxxxxxxx';

SELECT DB_NAME() AS DatabaseDangSuDung, @@SERVERNAME AS SqlServer;

SELECT
    MaNguoiDung,
    Email,
    SoDienThoai,
    TrangThaiTaiKhoan,
    SoLanDangNhapSai,
    KhoaDangNhapDen,
    CASE
        WHEN SoDienThoai = @Phone THEN 'SO DIEN THOAI KHOP CHINH XAC'
        WHEN SoDienThoai IS NULL OR LTRIM(RTRIM(SoDienThoai)) = ''
            THEN 'TAI KHOAN CHUA CO SO DIEN THOAI'
        ELSE 'KIEM TRA DINH DANG SO DIEN THOAI'
    END AS KetQuaKiemTra
FROM dbo.NGUOIDUNG
WHERE LOWER(Email) = LOWER(@Email)
   OR SoDienThoai = @Phone
ORDER BY MaNguoiDung;

/*
  - Neu khong co dong: dung nham DB, email chua ton tai hoac sai email.
  - Neu email va SDT thuoc hai MaNguoiDung: can lam ro du lieu; khong tu gop.
  - Neu SoDienThoai NULL/khac SDT nhap: can bo sung/dieu chinh qua OTP doi SDT.
  - Neu PENDING_EKYC: da xac minh OTP dang ky, CO THE dang nhap email/SDT.
  - Neu UNVERIFIED: can hoan thanh OTP dang ky truoc khi dang nhap.
  - Neu LOCKED/KhoaDangNhapDen tuong lai: can kiem tra trang thai khoa.
  - Neu Email va SDT khop 1 nguoi dung: can kiem tra MAT KHAU bang chinh
    quy trinh dang nhap, khong doc hay thu khop mat khau bang SQL.
*/
