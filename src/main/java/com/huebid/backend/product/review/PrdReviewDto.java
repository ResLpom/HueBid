package com.huebid.backend.product.review;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** API contracts. Never expose KhoaLuuTru or owner's personal identity documents. */
public final class PrdReviewDto {
    private PrdReviewDto() {}

    public record FileInfo(long maTepTaiSan, String loaiTep, String tenTepGoc,
                           String loaiMime, long dungLuongByte, boolean congKhai, int thuTuHienThi) {}
    public record History(long maLichSuKiemDuyet, String maHanhDong,
                          long maNguoiDung, String noiDung, LocalDateTime taoLuc) {}
    public record Summary(long maYeuCau, long maTaiSan, String maTaiSanHienThi, String tenTaiSan,
                          long maNguoiBan, String tenNguoiBan, String soDienThoaiNguoiBan,
                          String trangThaiYeuCau, LocalDateTime guiDuyetLuc) {}
    public record Page(List<Summary> content, int page, int size,
                       long totalElements, long totalPages, boolean empty) {}
    public record Detail(long maYeuCau, long maTaiSan, String maTaiSanHienThi, long maNguoiBan,
                         String tenNguoiBan, String soDienThoaiNguoiBan, String tenTaiSan, long maDanhMuc, String tenDanhMuc,
                         String moTa, String tinhTrangTaiSan, String xuatXu,
                         String diaDiemTaiSan, String ghiChuSoHuu,
                         BigDecimal giaKhoiDiem, BigDecimal giaDuTru,
                         BigDecimal buocGia, BigDecimal tienCocDeXuat,
                         String trangThaiYeuCau, boolean congKhai,
                         LocalDateTime guiDuyetLuc, LocalDateTime pheDuyetLuc,
                         String ghiChuKiemDuyetGanNhat,
                         List<FileInfo> tepTin, List<History> lichSu) {}

    public record Decision(String ghiChu, Boolean daKiemTraHoSo) {}
    public record Reason(String lyDo) {}
}
