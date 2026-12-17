# HueBid — Luxury Dark · Clean Source

Dự án đấu giá trực tuyến HUSC-09. Giao diện đồng bộ theo bản thiết kế đã duyệt: tông xanh đen và vàng champagne, Playfair Display cho thương hiệu/tiêu đề, Manrope cho nội dung và số liệu. Font được lưu cục bộ, không cần kết nối dịch vụ font bên ngoài.

## Cấu trúc
- `src/main/java/`: Backend Spring Boot 4, nghiệp vụ ACC, PRD, AUC, PAY, ORD, SNS.
- `src/main/resources/db/migration/`: migration SQL Server nguyên bản (không thay đổi schema).
- `src/main/resources/static/huebid/`: website chính, duy nhất.
  - `index.html`: khung giao diện và điều hướng responsive.
  - `assets/app.js`: tài khoản, xác minh, người bán, trang chủ, quản trị.
  - `assets/commerce.js`: đấu giá thời gian thực, ví, giao dịch, đơn hàng, thông báo, tìm kiếm và quản trị nghiệp vụ.
  - `assets/styles.css`, `commerce.css`, `auction-home.css`: style thành phần, phân hệ và danh sách phiên.
  - `assets/theme.css`: theme dùng chung, font, layout, màu, responsive.
  - `assets/fonts/`: font local và giấy phép OFL.
  - `v2/index.html`: chuyển hướng tương thích đường dẫn cũ sang website chính; không còn JS/CSS v2 độc lập.
- `src/test/java/`: giữ nguyên test Backend.
- `docs/`, `scripts/`, `diagnostics/`: hướng dẫn vận hành, launcher dev và SQL kiểm tra có chức năng riêng.

## Cách cập nhật an toàn lên máy đang chạy HueBid
1. Sao lưu database và thư mục dự án đang sử dụng. Đóng ứng dụng.
2. Giải nén ZIP sang **thư mục mới**. Không giải nén đè vào source cũ nếu muốn thư mục cuối cùng thật sạch.
3. Sao chép cấu hình môi trường của máy (DB_USER, DB_PASSWORD, JWT_SECRET, SMTP, cổng thanh toán...) từ cấu hình cũ. Không đưa thông tin thật vào Git.
4. **Sao chép nguyên thư mục `data-private/` từ dự án cũ sang thư mục mới** hoặc giữ nguyên đường dẫn storage đã cấu hình. Đây là dữ liệu vận hành (ảnh sản phẩm, giấy tờ sở hữu, hồ sơ eKYC, bằng chứng đơn hàng), không phải source code. Khi dùng DB cũ cần giữ đúng đường dẫn storage để dữ liệu liên kết vẫn đọc được. ZIP sạch không chứa dữ liệu riêng tư; ZIP gốc được giữ nguyên.
5. Cấu hình SQL Server hiện có. Bản này không yêu cầu migration mới; Spring Boot vẫn thực hiện các kiểm tra/migration đang được cấu hình từ source gốc.

## Chạy trên Windows (PowerShell)
Cần JDK 21, SQL Server và Maven hoặc Maven Wrapper có quyền tải dependency. Mở PowerShell tại thư mục có `pom.xml`. Đặt các biến môi trường theo cấu hình đang chạy trên máy. `.env.example` chỉ là template; Spring Boot không tự đọc mọi file .env trong quá trình chạy local. Ví dụ:

```powershell
$env:DB_HOST = "localhost"
$env:DB_PORT = "1433"
$env:DB_NAME = "HueBid"
$env:DB_USER = "YOUR_SQL_LOGIN"
$env:DB_PASSWORD = "YOUR_SQL_PASSWORD"
$env:JWT_SECRET = "YOUR_EXISTING_JWT_SECRET"
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

Nếu Maven đã được cài: `mvn clean test` rồi `mvn spring-boot:run`.
URL: http://localhost:8080/huebid/index.html

Docker: cấu hình `.env` dựa trên `.env.example`, kiểm tra đường dẫn lưu trữ và DB trước khi chạy `docker compose up --build`.

## Giao diện và chức năng
- Trang chủ và danh sách đấu giá đồng bộ giao diện; dữ liệu, ảnh và trạng thái lấy từ API thật. Bộ lọc nâng cao mở/đóng, không còn lặp danh sách nổi bật.
- Các màn hình đăng nhập, đăng ký, OTP, khôi phục, hồ sơ/eKYC, đăng bán, tải hồ sơ, kiểm duyệt, chi tiết sản phẩm, phòng đấu giá, ví, đơn hàng, tranh chấp, thông báo và tìm kiếm dùng theme thống nhất.
- ADMIN có sidebar mới, tổng quan lấy số liệu từ API thống kê, danh sách kiểm duyệt và các màn hình điều hành riêng. Các quyền và API nghiệp vụ được giữ lại; menu không thay thế kiểm tra quyền máy chủ.
- Ví duy trì QR/chuyển khoản, VNPay, MoMo, mô phỏng và ADMIN Test Credit theo điều kiện gốc. Các nút thanh toán thật chỉ được bật khi capability Backend cho phép. Không có dữ liệu hoặc giao dịch giả được nhúng vào source production.

## Hướng dẫn chuyên sâu
- `docs/DEV_EKYC_MOCK.md`: eKYC mô phỏng.
- `docs/DEV_EKYC_MOCK_AND_TEST_CREDIT_VI.md`: eKYC và ADMIN Test Credit trên HueBidDemo.
- `docs/ADMIN_TEST_CREDIT_VI.md`: cấp tiền test, chỉ trong điều kiện dev/database demo.
- `docs/APPROVED_PRD_AUCTION_PICKER.md`: chọn sản phẩm đã duyệt để mở phiên.
- `docs/ORD_ORDER_WORKFLOW_V27_VI.md`: đơn hàng và giao nhận.
- `docs/SEPAY_QR_SETUP_VI.md`: QR và webhook thanh toán.
Không chạy chẩn đoán hoặc script tự tạo/cấp quyền demo trên DB thật.

## Kiểm tra và giới hạn bàn giao
Đã kiểm tra cú pháp JavaScript, liên kết asset, đối chiếu Java/test/migration với ZIP đầu vào, và xem thực tế trang chủ, bộ lọc, đăng nhập, tổng quan admin, ví với fixture GET cô lập ngoài source bàn giao. Không gửi giao dịch thật. Chưa kiểm thử tích hợp end-to-end với SQL Server, SMTP và các cổng thanh toán thật; Maven Wrapper không tải được distribution trong môi trường thực hiện. Khi chạy trên máy có dependency/database, cần chạy test và kiểm thử các luồng ACC/PRD/AUC/PAY/ORD/SNS/ADMIN trước khi dùng production.

## Dọn dẹp
Bản bàn giao bỏ `target/`, cây project lồng không dùng, source trùng trong storage, IDE cache, manifest bản vá cũ, các README bản vá đã hết hiệu lực và JS/CSS v2 cũ. Giữ nguyên dependency, migration, class Java, test, tài liệu vận hành và launcher. Không xóa hoặc sửa file ZIP nguồn.
