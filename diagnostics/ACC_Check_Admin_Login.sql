USE HueBid;
GO

-- 1. Xac nhan database dang duoc chon
SELECT DB_NAME() AS DatabaseDangKiemTra;
GO

-- 2. Kiem tra tai khoan ADMIN: khong hien toan bo BCrypt hash
SELECT
    u.MaNguoiDung,
    u.Email,
    u.SoDienThoai,
    u.TrangThaiTaiKhoan,
    u.SoLanDangNhapSai,
    u.KhoaDangNhapDen,
    CASE
        WHEN u.MatKhauMaHoa IS NULL OR LTRIM(RTRIM(u.MatKhauMaHoa)) = ''
            THEN N'THIEU HASH'
        WHEN LEN(u.MatKhauMaHoa) = 60
             AND LEFT(u.MatKhauMaHoa, 4) IN ('$2a$', '$2b$', '$2y$')
            THEN N'DUNG DINH DANG BCRYPT'
        ELSE N'KHONG DUNG DINH DANG BCRYPT'
    END AS KiemTraHash,
    LEN(u.MatKhauMaHoa) AS DoDaiHash,
    CASE
        WHEN u.KhoaDangNhapDen IS NOT NULL
             AND u.KhoaDangNhapDen > SYSUTCDATETIME()
            THEN N'DANG KHOA TAM THOI'
        ELSE N'KHONG KHOA TAM THOI'
    END AS KiemTraKhoa
FROM dbo.NGUOIDUNG u
WHERE LOWER(u.Email) = LOWER('THAY_EMAIL_ADMIN_VAO_DAY');
GO

-- 3. Kiem tra vai tro cua ADMIN
SELECT
    u.MaNguoiDung,
    u.Email,
    u.TrangThaiTaiKhoan,
    r.TenVaiTro,
    r.DangHoatDong
FROM dbo.NGUOIDUNG u
LEFT JOIN dbo.VAITRONGUOIDUNG ur ON ur.MaNguoiDung = u.MaNguoiDung
LEFT JOIN dbo.VAITRO r ON r.MaVaiTro = ur.MaVaiTro
WHERE LOWER(u.Email) = LOWER('THAY_EMAIL_ADMIN_VAO_DAY');
GO
