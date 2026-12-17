# HueBid — chạy eKYC giả lập local trên database HueBid

## Phạm vi và cảnh báo quan trọng

Phiên bản launcher này được cấu hình để dùng **database hiện có `HueBid`** theo yêu cầu. Vì vậy, tài khoản test, trạng thái tài khoản và hồ sơ eKYC giả lập sẽ được ghi vào chính database này. Chỉ dùng một tài khoản test mới, không dùng tài khoản thật đang hoạt động để chạy quy trình eKYC mock.

Chế độ này chỉ phục vụ phát triển/kiểm thử trên máy local. Nó **không** đọc CCCD, không kiểm tra người thật, không thực hiện OCR hoặc face match thật và không có giá trị pháp lý. Provider trả về dữ liệu tổng hợp:

- Số CCCD giả: `900000000000 + MaNguoiDung` (12 chữ số).
- Họ tên giả: `HUEBID DEMO USER`.
- Ngày sinh giả: `2000-01-01`.
- Kết quả mặc định: liveness `true`, điểm khớp `96.50`.
- Ảnh bằng chứng được sinh tự động và đóng dấu `MOCK ONLY / NOT ID VERIFIED`.

**Chỉ upload hai ảnh mẫu** trong `demo-assets/ekyc-mock/`. Không tải CCCD thật, ảnh khuôn mặt thật hoặc dữ liệu cá nhân thật. Không chạy launcher này trên hosting/public server.

> **Muốn bật đồng thời cấp tiền thử nghiệm và eKYC Mock:** không dùng launcher `run-ekyc-mock.ps1` của tài liệu này vì launcher đó chỉ dành cho quy trình mock trên database `HueBid`. Hãy dùng `scripts/run-ekyc-mock-and-test-credit.ps1`, chạy riêng trên `HueBidDemo`; xem `docs/DEV_EKYC_MOCK_AND_TEST_CREDIT_VI.md`.

## 1. Database được sử dụng

- Database ứng dụng: `HueBid` (database đang có tài khoản hiện tại).
- SQL Server bắt buộc là local: `localhost:1433`.
- File eKYC mock được lưu tách riêng tại `%LOCALAPPDATA%\HueBid-Mock\ekyc`.
- Launcher yêu cầu gõ chính xác `HUEBID` để xác nhận trước khi chạy.

Ứng dụng vẫn bật Flyway. Nếu `HueBid` còn migration chưa áp dụng, Flyway có thể thực hiện các migration còn thiếu khi khởi động. Kiểm tra lịch sử Flyway và sao lưu database trước khi chạy nếu chưa chắc trạng thái schema. Không chạy script tạo database `HueBidDemo` và không dùng `diagnostics/05_promote_demo_admin.sql` trong quy trình này.

## 2. Khởi động mock

1. Đảm bảo SQL Server local đang chạy và TCP/IP port `1433` được bật.
2. Tạo file `.env` từ `.env.example` nếu chưa có; điền `DB_USER` và `DB_PASSWORD` cho SQL Server. Có thể để `JWT_SECRET` trống; launcher tự sinh secret dùng riêng cho phiên local.
3. Mở PowerShell tại thư mục dự án `huebid-backend`.
4. Chạy:

   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
   .\scripts\run-ekyc-mock.ps1
   ```

5. Đọc cảnh báo và gõ `HUEBID` để xác nhận dùng database chính `HueBid`.

Launcher ép cấu hình sang `localhost:1433 / HueBid`, bật `dev,ekyc-mock`, bật hai cờ opt-in và chuyển file eKYC mock sang `%LOCALAPPDATA%\HueBid-Mock\ekyc`. Provider Java còn kiểm tra độc lập rằng SQL Server là local, mock được bật rõ ràng và file store nằm trong thư mục mock riêng. Profile `prod` không thể bật đồng thời với Mock Provider.

## 3. Tài khoản ADMIN

Không tự động nâng quyền ADMIN cho tài khoản test trong database `HueBid`. Trước tiên kiểm tra tài khoản ADMIN đang có bằng truy vấn chỉ đọc:

```sql
USE HueBid;
GO
SELECT nd.MaNguoiDung, nd.Email, nd.TrangThaiTaiKhoan,
       vt.TenVaiTro, vt.DangHoatDong AS VaiTroDangHoatDong
FROM dbo.NGUOIDUNG nd
JOIN dbo.VAITRONGUOIDUNG vtn ON vtn.MaNguoiDung = nd.MaNguoiDung
JOIN dbo.VAITRO vt ON vt.MaVaiTro = vtn.MaVaiTro
WHERE vt.TenVaiTro = 'ADMIN';
GO
```

Dùng một ADMIN `ACTIVE` đã tồn tại để duyệt hồ sơ. Nếu không có ADMIN hoạt động, dừng và rà soát phân quyền trước khi cấp quyền; không chạy script `05_promote_demo_admin.sql` vì script đó chỉ dành cho `HueBidDemo`.

## 4. Kiểm thử eKYC của người dùng

1. Đăng ký một email test mới, chưa tồn tại trong `HueBid`.
2. Xác minh OTP; tài khoản phải chuyển sang `PENDING_EKYC`.
3. Mở trang eKYC. Tải hai ảnh mẫu `mock-cccd-front.png` và `mock-cccd-back.png`.
4. Nhấn **Đọc thông tin CCCD**. Dữ liệu hiển thị phải là số giả do server sinh, tên `HUEBID DEMO USER`, ngày sinh `2000-01-01`.
5. Nhấn **Tạo phiên xác minh khuôn mặt**. Mock không mở camera; phiên trả về URL `about:blank#HUEBID_MOCK_NO_CAMERA_REQUIRED`.
6. Nhấn **Gửi hồ sơ cho ADMIN duyệt**. Hồ sơ phải chuyển `EKYC_REVIEWING`.
7. ADMIN `ACTIVE` mở **Quản trị → Duyệt hồ sơ eKYC**, kiểm tra ảnh mẫu và ảnh bằng chứng có watermark mock, sau đó phê duyệt.
8. Tài khoản test phải chuyển `ACTIVE` và được cấp `BIDDER` + `SELLER` theo luồng hiện tại.

## 5. Kiểm thử tình huống thất bại (tuỳ chọn)

API này chỉ tồn tại khi profile mock local được bật và yêu cầu JWT của chính tài khoản test:

- `GET /api/v1/dev/ekyc-mock/status`
- `POST /api/v1/dev/ekyc-mock/scenario` với JSON `{"scenario":"LOW_SCORE"}` hoặc `{"scenario":"NOT_LIVE"}`

`LOW_SCORE` trả điểm giả 65.00; `NOT_LIVE` trả liveness false. Cả hai phải bị `EkycSubmissionPolicy` từ chối, không được chuyển hồ sơ sang `EKYC_REVIEWING`. Đặt lại bằng `{"scenario":"PASS"}`.

## 6. Những chức năng vẫn bị khóa riêng

- Nạp tiền demo trong PAY vẫn chỉ cho phép `HueBidDemo`; không thay đổi guard tài chính để tránh tạo tiền thử nghiệm trong database `HueBid`.
- Face session có hạn 5 phút và chỉ dùng một lần.
- Scenario được giữ trong bộ nhớ ứng dụng và mặc định `PASS` sau khi restart.
- Không có camera/liveness thật; điểm số không có giá trị định danh.
- Không deploy profile `dev` hoặc `ekyc-mock` lên hosting/public server.
