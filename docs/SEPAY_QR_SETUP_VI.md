# HueBid – cấu hình QR chuyển khoản SePay

## 1. Điều kiện trước khi bật

- HueBid phải có HTTPS public endpoint.
- Tài khoản ngân hàng nhận tiền phải được liên kết trong SePay.
- Không dùng tài khoản ngân hàng cá nhân của người khác nếu chưa có ủy quyền.
- Chỉ bật QR khi `DB_NAME()` là `HueBid`; code tự khóa QR ở database khác.
- Không dùng nút Test Send của SePay để chứng minh tiền thật đã vào ví. Test Send chỉ kiểm tra đường truyền webhook.

## 2. Cấu hình mã chuyển khoản SePay

Trong SePay: **Cấu hình Công ty → Cấu hình chung → Cấu trúc mã thanh toán**:

- Bật nhận diện mã thanh toán.
- Tiền tố: `HB`.
- Độ dài hậu tố tối thiểu: `12`.
- Độ dài hậu tố tối đa: `12`.
- Loại ký tự: **Số và chữ (A-Z, 0-9)**.
- Lưu cấu hình.

HueBid sinh mã dạng `HB` + 12 ký tự chữ/số ngẫu nhiên. Mỗi yêu cầu nạp tiền có mã riêng và được đặt UNIQUE trong SQL Server.

## 3. Tạo webhook SePay

Trong SePay: **Tích hợp → Webhooks → Thêm webhook**:

- URL: `https://<TEN-MIEN-HUEBID>/api/v1/wallet/webhooks/sepay`
- Sự kiện: **Có tiền vào (Money in / In only)**.
- Content-Type: `application/json`.
- Tài khoản ngân hàng: chọn đúng tài khoản nhận tiền đã cấu hình trong HueBid.
- Bộ lọc mã thanh toán: chọn tiền tố `HB`.
- Bật bỏ qua giao dịch không có mã thanh toán (nếu cấu hình dashboard có tùy chọn này).
- Bảo mật: **HMAC-SHA256**.
- Tạo Secret Key và sao chép ngay. Không gửi Secret Key qua chat, email hoặc commit vào Git.
- Bật tự động retry khi endpoint trả mã HTTP ngoài 2xx.
- Lưu webhook.

SePay gửi:
- `X-SePay-Signature: sha256=<hex>`
- `X-SePay-Timestamp: <unix-seconds>`
- JSON body có `id`, `accountNumber`, `code`, `transferType`, `transferAmount`, `referenceCode`, ...

HueBid xác minh HMAC trên chính raw body và timestamp với cửa sổ ±5 phút.

## 4. Khai báo biến môi trường trên máy chủ HueBid

Điền trong môi trường chạy Backend (hoặc file `.env` mà launcher/deployment đang nạp):

```dotenv
HUEBID_QR_ENABLED=true
HUEBID_QR_BANK_CODE=<MA-NGAN-HANG-VIETQR>
HUEBID_QR_ACCOUNT_NUMBER=<SO-TAI-KHOAN-NHAN>
HUEBID_QR_ACCOUNT_NAME=<TEN-CHU-TAI-KHOAN>
HUEBID_QR_CODE_PREFIX=HB
HUEBID_QR_EXPIRY_MINUTES=15
SEPAY_WEBHOOK_SECRET=<HMAC-SECRET-TAO-TRONG-SEPAY>
```

Không đưa giá trị bí mật thật vào Git hoặc tài liệu chia sẻ. Không gửi `SEPAY_WEBHOOK_SECRET` trong cuộc trò chuyện.

`HUEBID_QR_BANK_CODE` phải là mã ngắn được VietQR chấp nhận, không phải tên ngân hàng tùy ý. Số tài khoản giữ nguyên dạng chuỗi để không mất số 0 đầu.

Khởi động lại Backend sau khi khai báo biến môi trường.

## 5. Flyway và kiểm tra

Khi Backend khởi động trên `HueBid`, Flyway chạy migration `V15__sepay_qr_bank_transfer.sql`:

- thêm mã chuyển khoản, hạn thanh toán, thời điểm thanh toán;
- tạo UNIQUE cho mã chuyển khoản và mã giao dịch SePay;
- tạo bảng `SEPAY_WEBHOOK_EVENT` để chống xử lý lặp;
- tạo UNIQUE filtered index ngăn nhiều QR PENDING trên cùng ví.

Không xóa database, không sửa số dư trực tiếp.

## 6. Nguyên tắc xử lý

- Chỉ `transferType=in`, đúng tài khoản nhận, đúng payment code, đúng số tiền và còn hạn mới được cộng tiền.
- IPN hợp lệ được lưu theo `ProviderTransactionId` UNIQUE.
- Trong cùng một DB transaction: đổi giao dịch PENDING → SUCCESS, cộng `VIDIENTU.SoDuKhaDung`, ghi `SOGIAODICHVI` loại `TOPUP`, cập nhật sự kiện webhook.
- Nếu sai số tiền, đến muộn hoặc ví không ACTIVE: giao dịch chuyển `REVIEW`, không cộng ví.
- Webhook lặp: trả thành công nhưng không cộng lại.
- Lỗi DB giữa chừng: toàn bộ transaction rollback để SePay có thể retry.

## 7. Không chạy thử giao dịch giả trên HueBid

Không gửi webhook tự tạo hoặc Test Send mang số tiền giả tới database `HueBid`. Với HueBid, chỉ thử bằng giao dịch chuyển khoản ngân hàng thật có giá trị nhỏ sau khi đã kiểm tra toàn bộ cấu hình và xác nhận tài khoản nhận là của dự án. Local eKYC mock launcher cố ý ép `HUEBID_QR_ENABLED=false`.
