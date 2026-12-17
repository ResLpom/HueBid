# HueBid — bật đồng thời eKYC Mock và ADMIN Test Credit (local)

## 1. Phạm vi và giới hạn an toàn

Launcher `scripts/run-ekyc-mock-and-test-credit.ps1` bật đồng thời:

- **eKYC Mock:** OCR/CCCD tổng hợp và xác minh khuôn mặt giả lập. Không mở camera, không nhận diện người thật, không có giá trị pháp lý.
- **ADMIN Test Credit:** ADMIN `ACTIVE` được cấp số dư thử nghiệm cho tài khoản `ACTIVE`; hệ thống ghi giao dịch `TOPUP/INTERNAL` và Ledger trong cùng transaction.

Hai chức năng chỉ chạy với Spring profiles `dev,ekyc-mock` và database local `HueBidDemo`. Script không sử dụng database `HueBid`, không thêm `HueBid` vào allow-list, và không bật SePay QR thật. Đây không phải nạp tiền thật, chuyển tiền, hoặc xác minh danh tính thật.

**Không dùng CCCD/ảnh khuôn mặt thật. Không deploy profile `dev` hoặc `ekyc-mock` lên hosting/public server.**

## 2. Chuẩn bị database HueBidDemo

Nếu đã có `HueBidDemo` với schema HueBid phù hợp, chuyển sang mục 3.

Nếu chưa có database:

1. Mở SSMS và chạy `diagnostics/04_create_huebid_demo_database.sql` để tạo database rỗng `HueBidDemo`.
2. Đảm bảo SQL login dùng trong `.env` có quyền tạo bảng/index và chạy Flyway trên database này (dùng `sa` cho môi trường local nếu phù hợp).
3. Lần khởi động đầu, Flyway sẽ chạy các migration trong `src/main/resources/db/migration` để tạo schema. Không trỏ launcher sang `HueBid` để né bước này.

`HueBidDemo` là môi trường riêng. Tài khoản đã đăng ký trong `HueBid` không tự xuất hiện trong `HueBidDemo`; hãy tạo tài khoản test riêng hoặc khôi phục một bản sao thử nghiệm đã được tách biệt.

## 3. Cấu hình và khởi động

1. Tạo `.env` từ `.env.example` nếu chưa có. Điền `DB_USER` và `DB_PASSWORD` của SQL Server local. Có thể để `JWT_SECRET` trống; launcher sẽ sinh secret cho phiên local.
2. Mở PowerShell tại thư mục `huebid-backend`.
3. Chạy:

   ```powershell
   Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass -Force
   .\scripts\run-ekyc-mock-and-test-credit.ps1
   ```

4. Đọc cảnh báo và nhập chính xác `HUEBIDDEMO`.

Launcher tự đặt:

| Cấu hình | Giá trị |
|---|---|
| `DB_HOST` / `DB_PORT` / `DB_NAME` | `localhost` / `1433` / `HueBidDemo` |
| `SPRING_PROFILES_ACTIVE` | `dev,ekyc-mock` |
| `HUEBID_MOCK_EKYC_ENABLED` | `true` |
| `HUEBID_MOCK_EKYC_ALLOW_MAIN_DB` | `false` |
| `HUEBID_ADMIN_TEST_CREDIT_ENABLED` | `true` |
| `HUEBID_ADMIN_TEST_CREDIT_DATABASES` | `HueBidDemo` |
| `HUEBID_QR_ENABLED` | `false` |
| `HUEBID_DEMO_MONEY_ENABLED` | `false` |

Script chạy `clean` trước `spring-boot:run` để loại bỏ `.class` cũ còn sót sau khi đổi package, đồng thời giữ file eKYC mock riêng tại `%LOCALAPPDATA%\HueBid-Mock\HueBidDemo\ekyc`.

## 4. Chuẩn bị tài khoản ADMIN và người dùng eKYC

Với database mới, cần tạo tài khoản trong `HueBidDemo`:

1. Khởi động website và đăng ký một tài khoản test dành riêng cho ADMIN; xác minh OTP.
2. Mở `diagnostics/05_promote_demo_admin.sql`, thay `REPLACE_WITH_DEMO_ADMIN_EMAIL` bằng email test vừa đăng ký, rồi chạy script trong SSMS. Script tự kiểm tra `DB_NAME()` và chỉ cho phép chạy trong `HueBidDemo`.
3. Đăng nhập lại bằng tài khoản ADMIN test. Tài khoản phải có `TrangThaiTaiKhoan='ACTIVE'` và vai trò ADMIN đang hoạt động.
4. Đăng ký một tài khoản test thứ hai để thực hiện eKYC. Không dùng tài khoản thật.

Không chạy script nâng quyền ADMIN trên database `HueBid`.

## 5. Kiểm thử eKYC Mock

1. Đăng ký tài khoản test thứ hai và xác minh OTP; trạng thái cần đạt `PENDING_EKYC`.
2. Tại trang eKYC, chỉ upload hai ảnh mẫu `demo-assets/ekyc-mock/mock-cccd-front.png` và `mock-cccd-back.png`.
3. Thực hiện đọc thông tin CCCD. Server trả dữ liệu tổng hợp: tên `HUEBID DEMO USER`, ngày sinh `2000-01-01`, số CCCD giả.
4. Thực hiện phiên xác minh khuôn mặt. Mock trả kết quả tổng hợp, không bật camera và không xác minh người thật.
5. Gửi hồ sơ để ADMIN duyệt. Dùng tài khoản ADMIN test để duyệt hồ sơ trong trang quản trị.

Kết quả mặc định của mock là PASS (điểm giả 96.50). Có thể kiểm tra tình huống thất bại qua API dev-only:

- `GET /api/v1/dev/ekyc-mock/status`
- `POST /api/v1/dev/ekyc-mock/scenario` với `{"scenario":"LOW_SCORE"}`, `{"scenario":"NOT_LIVE"}` hoặc đặt lại `{"scenario":"PASS"}`.

`LOW_SCORE` và `NOT_LIVE` là dữ liệu mô phỏng, phải bị chính sách eKYC từ chối. Không dùng các kết quả này để kết luận danh tính thật.

## 6. Kiểm thử ADMIN Test Credit

1. Đăng nhập bằng ADMIN test `ACTIVE`.
2. Mở **Ví & cọc**. Khối **Cấp tiền thử nghiệm cho tài khoản** sẽ xuất hiện nếu Backend trả `adminTestCreditEnabled=true`.
3. Tìm và chọn tài khoản nhận tiền đang `ACTIVE` (có thể chọn chính ADMIN test).
4. Nhập số tiền VND, nội dung ghi nhận và xác nhận.
5. Kiểm tra số dư ví và lịch sử giao dịch/Ledger của tài khoản nhận.

Khoản cấp không trừ từ ví ADMIN. Hệ thống ghi giao dịch `TOPUP` với phương thức `INTERNAL`, lưu mã ADMIN trong nội dung kiểm toán và ghi Ledger trong cùng transaction. `Idempotency-Key` chống cấp trùng khi gửi lại cùng yêu cầu. Đây chỉ là số dư thử nghiệm trong `HueBidDemo`, không có giá trị tiền thật.

## 7. Nếu hai chức năng chưa xuất hiện

- Kiểm tra Terminal có profile `dev,ekyc-mock` và database `HueBidDemo`.
- Kiểm tra tài khoản hiện tại là ADMIN `ACTIVE`; tài khoản thường sẽ không thấy phần cấp tiền.
- Nếu khối cấp tiền vẫn báo tắt, kiểm tra môi trường đang dùng đúng launcher mới và source có implementation ADMIN Test Credit V16.
- Nếu ứng dụng không kết nối được, kiểm tra SQL Server local port `1433`, database `HueBidDemo`, `DB_USER` và `DB_PASSWORD`.
- Nếu Flyway báo lỗi, dừng lại và kiểm tra lịch sử migration trong `HueBidDemo`; không chạy lại các script tạo schema thủ công trên `HueBid`.

## 8. Các chức năng vẫn bị khóa

- SePay QR và callback/IPN ngân hàng thật vẫn tắt.
- `HueBid` không được đưa vào allow-list cấp tiền thử nghiệm.
- Mock không đọc CCCD thật, không dùng camera, không nhận diện khuôn mặt thật.
- Không đưa launcher hoặc profile `dev,ekyc-mock` lên hosting/public server.
