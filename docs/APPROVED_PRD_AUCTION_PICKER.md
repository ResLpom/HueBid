# HueBid – Chọn sản phẩm đã duyệt để tạo phiên (07/11/2026)

## Thay đổi có phạm vi
- Giữ nguyên toàn bộ theme và bố cục HueBid đã chốt.
- Ở `#/admin/auctions`, thay ô nhập số `MaYeuCau` bằng dropdown hiển thị `TenTaiSan · Yêu cầu #MaYeuCau · Tài sản MaTaiSanHienThi`.
- Backend chỉ trả yêu cầu `APPROVED`, tài sản `CongKhai=1` và chưa tồn tại bản ghi trong `PHIENDAUGIA`, đúng cùng điều kiện tạo phiên. Các sản phẩm đã có phiên kể cả đã hủy đều không xuất hiện vì quy tắc tạo phiên hiện tại không cho tạo lần nữa.
- API mới: `GET /api/v1/auctions/admin/eligible-requests`, yêu cầu Bearer JWT và role ADMIN.
- Form vẫn gửi **mã yêu cầu nội bộ** `maYeuCau` vào `POST /api/v1/auctions`.
- Sau khi chọn, một dòng phụ hiển thị tên đầy đủ và mã yêu cầu; khi không có kết quả hoặc API lỗi, không cho bấm Tạo phiên và hiển thị hướng dẫn.
- Không đổi database schema, migration, nghiệp vụ mở/đóng phiên và eKYC Mock trên `HueBid`.

## Cập nhật nhanh trên project đang chạy
Copy 5 file được sửa (AucService.java, AucController.java, commerce.js, app.js, index.html) vào đúng vị trí tương ứng rồi restart Spring Boot, Ctrl+Shift+R.

## Kiểm tra thủ công
1. ADMIN đăng nhập, vào `#/admin/auctions`: sản phẩm đã duyệt và chưa có phiên xuất hiện theo tên.
2. Chọn `Biển số đẹp 81C-29999 · Yêu cầu #2` và nhập thời gian hợp lệ; tạo một phiên.
3. Sau khi tạo thành công, sản phẩm không còn trong dropdown.
4. Yêu cầu DRAFT, PENDING_REVIEW, REJECTED hoặc sản phẩm đã có phiên không xuất hiện.
5. BIDDER/SELLER không gọi được API danh sách ADMIN (403).

Lưu ý: bản ZIP này chưa được kết nối SQL Server thực tế trong môi trường tạo bản vá.
