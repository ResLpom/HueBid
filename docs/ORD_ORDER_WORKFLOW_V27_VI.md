# HueBid ORD — Hoàn thiện giao diện đơn hàng

## Phạm vi cập nhật

- Không tạo bảng mới và không sửa các migration hiện có.
- Dùng lại `DONHANG`, `VANCHUYEN`, `BANGCHUNGVANCHUYEN`, `TRANHCHAP`,
  `BANGCHUNGTRANHCHAP`, `DANHGIAGIAODICH`, `GIAODICHTHANHTOAN`,
  `HOSONGUOIDUNG`, `NGUOIDUNG` và `TEPTAISAN`.
- Bổ sung ảnh tài sản công khai vào danh sách/chi tiết đơn hàng.
- Bổ sung thông tin người mua, người bán và lịch sử thanh toán cho các bên của đơn hàng.
- Bổ sung trang ADMIN quản lý đơn hàng và hàng đợi tranh chấp.

## Chạy chức năng giao nhận trên máy cá nhân

Mở PowerShell tại thư mục `huebid-backend`, đặt profile phát triển trước khi chạy:

```powershell
$env:SPRING_PROFILES_ACTIVE = "dev"
$env:HUEBID_ORDER_DEMO_DELIVERY_ENABLED = "true"
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

`application-dev.yml` chỉ bật thao tác người bán xác nhận trạng thái giao hàng khi ứng dụng chạy bằng profile `dev`.
Trong profile `prod`, chức năng này không được bật bởi cấu hình trên.

## Quy trình kiểm tra ORD

1. Đăng nhập bằng tài khoản người mua đã được eKYC và có vai trò BIDDER.
2. Tham gia phiên đấu giá, đặt giá hợp lệ và trở thành người thắng khi phiên kết thúc.
3. Hệ thống tự tạo đơn hàng. Mở **Đơn hàng** để xem đơn mới.
4. Người mua nạp tiền vào ví bằng phương thức đã được cấu hình; số dư khả dụng phải đủ số tiền còn phải trả và tiền cọc thắng phải còn hợp lệ.
5. Người mua mở chi tiết đơn hàng và thanh toán bằng ví HueBid.
6. Người bán mở cùng đơn hàng, nhập đơn vị vận chuyển, mã vận đơn và tải ảnh bàn giao JPG/PNG.
7. Người bán xác nhận trạng thái đã giao (chỉ trong profile `dev`).
8. Người mua xác nhận đã nhận đủ hàng. Đơn hàng chuyển sang hoàn tất nếu không có tranh chấp đang mở.
9. Nếu có vấn đề, người mua hoặc người bán gửi tranh chấp kèm bằng chứng. Đơn hàng chuyển sang trạng thái tranh chấp.
10. ADMIN mở **Quản trị → Quản lý đơn hàng · Tranh chấp**, xem hồ sơ đơn hàng, bằng chứng và lưu kết luận tối thiểu 50 ký tự.
11. Sau khi đơn hàng hoàn tất, mỗi bên có thể gửi một đánh giá giao dịch.

## Cấp số dư để kiểm thử

Không tự động cộng tiền vào ví khi người dùng mở đơn hàng. Muốn kiểm tra thanh toán, hãy dùng một trong hai cách:

- Nạp tiền qua cổng thanh toán đã cấu hình và được webhook xác minh; hoặc
- Chỉ trên database cô lập `HueBidDemo`, bật chức năng ADMIN cấp số dư kiểm thử theo hướng dẫn `docs/ADMIN_TEST_CREDIT_VI.md`.

Không đưa database thật `HueBid` vào danh sách database được phép cấp số dư kiểm thử.

## Các điểm cần lưu ý

- Ảnh tài sản trong đơn hàng chỉ lấy từ tệp IMAGE được công khai, tài sản đang công khai và yêu cầu niêm yết đã được duyệt. Hồ sơ sở hữu riêng tư không bị đưa ra màn hình.
- Bằng chứng giao hàng/tranh chấp được lưu riêng tư; chỉ người mua, người bán của đơn hàng và ADMIN được tải.
- Xác nhận hoàn tất đơn hàng không đồng nghĩa với giải ngân. Giải ngân vẫn cần đối soát tài chính hợp lệ.
- Giao diện không hiển thị nhãn “DEMO”; cấu hình kiểm soát môi trường vẫn được giữ ở Backend.
