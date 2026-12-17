# Cấp tiền thử nghiệm cho tài khoản HueBid (ADMIN)

## Phạm vi

Tính năng này chỉ dùng để kiểm thử ví. ADMIN ACTIVE có thể chọn một tài khoản ACTIVE,
cấp số dư thử nghiệm vào ví của tài khoản đó hoặc vào chính ví ADMIN. Khoản cấp không
bị trừ từ ví ADMIN. Hệ thống ghi giao dịch `TOPUP` với phương thức `INTERNAL`, lưu
mã ADMIN trong nội dung kiểm toán và ghi `SOGIAODICHVI` trong cùng database transaction.
Mã `Idempotency-Key` ngăn một yêu cầu gửi lại tạo khoản cấp trùng.

Đây **không phải** chức năng nạp tiền thật, chuyển tiền giữa người dùng hay chi trả.
Không bật tính năng này trên database `HueBid` đang sử dụng thật.

## Điều kiện bắt buộc

- Tài khoản đăng nhập có vai trò `ADMIN` đang hoạt động (`TrangThaiTaiKhoan='ACTIVE'`).
- Chạy Spring profile `dev`.
- Database hiện tại phải là `HueBidDemo` và đã có schema/migrations HueBid phù hợp.
- `HUEBID_ADMIN_TEST_CREDIT_ENABLED=true`.
- `HUEBID_ADMIN_TEST_CREDIT_DATABASES` phải chứa `HueBidDemo`.

Mặc định tính năng tắt. Nếu database `HueBidDemo` chưa được tạo/khôi phục, hãy tạo bản
sao thử nghiệm riêng và chạy migrations trước; không đổi allow-list thành `HueBid`.

## Bật đồng thời với eKYC Mock

Để bật cả ADMIN Test Credit và xác minh khuôn mặt mô phỏng trong cùng một lần chạy, dùng `scripts/run-ekyc-mock-and-test-credit.ps1`. Launcher này chỉ kết nối `localhost:1433 / HueBidDemo`, giữ SePay QR tắt và chạy `clean` trước khi khởi động. Xem hướng dẫn đầy đủ tại `docs/DEV_EKYC_MOCK_AND_TEST_CREDIT_VI.md`.

## Bật trong PowerShell

Mở PowerShell tại thư mục `huebid-backend` và chạy trong **cùng cửa sổ**:

```powershell
$env:SPRING_PROFILES_ACTIVE = "dev"
$env:DB_NAME = "HueBidDemo"
$env:HUEBID_ADMIN_TEST_CREDIT_ENABLED = "true"
$env:HUEBID_ADMIN_TEST_CREDIT_DATABASES = "HueBidDemo"

# DB_HOST, DB_PORT, DB_USER, DB_PASSWORD và JWT_SECRET
# vẫn phải được cấu hình như khi chạy HueBid bình thường.
.\mvnw.cmd spring-boot:run
```

Nếu SQL Server chưa có database `HueBidDemo`, ứng dụng sẽ không kết nối được. Không dùng
các lệnh trên khi đang kết nối database `HueBid` thật.

## Cách sử dụng

1. Đăng nhập bằng tài khoản ADMIN ACTIVE.
2. Mở **Ví & cọc**. Phần **Cấp tiền thử nghiệm cho tài khoản** sẽ xuất hiện khi toàn bộ
   điều kiện ở trên hợp lệ.
3. Tìm theo mã tài khoản, tên đăng nhập hoặc email.
4. Chọn tài khoản nhận tiền trong danh sách tài khoản ACTIVE.
5. Nhập số tiền VND và nội dung ghi nhận, sau đó xác nhận.
6. Kiểm tra số dư và sổ giao dịch của ví nhận.

Không thể cấp cho tài khoản chưa ACTIVE. Mỗi lần cấp tiền tạo một giao dịch và một dòng
Ledger; không sửa trực tiếp số dư bằng SQL.

## Kiểm tra ADMIN ACTIVE

Chạy câu SQL sau trong database thử nghiệm:

```sql
SELECT
    DB_NAME() AS TenDatabase,
    u.MaNguoiDung,
    u.TenDangNhap,
    u.TrangThaiTaiKhoan,
    r.TenVaiTro,
    r.DangHoatDong
FROM dbo.NGUOIDUNG u
JOIN dbo.VAITRONGUOIDUNG vr ON vr.MaNguoiDung = u.MaNguoiDung
JOIN dbo.VAITRO r ON r.MaVaiTro = vr.MaVaiTro
WHERE u.TrangThaiTaiKhoan = 'ACTIVE'
  AND r.TenVaiTro = 'ADMIN'
  AND r.DangHoatDong = 1;
```

Nếu không có kết quả, cần xử lý trạng thái/phân quyền ADMIN đúng quy trình trước khi cấp tiền.
