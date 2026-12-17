package com.huebid.backend.product.tracking;

import java.time.LocalDateTime;
import java.util.List;

/** Status read models. No private file paths, document URLs or identity data. */
public final class PrdSellerTrackingDto {
    private PrdSellerTrackingDto() {}

    public record Summary(long maYeuCau, long maTaiSan, String tenTaiSan,
                          String trangThaiYeuCau, boolean congKhai,
                          LocalDateTime guiDuyetLuc, LocalDateTime pheDuyetLuc,
                          String ghiChuKiemDuyetGanNhat) {}

    public record History(long maLichSuKiemDuyet, String maHanhDong,
                          String noiDung, LocalDateTime taoLuc) {}

    public record Detail(Summary yeuCau, List<History> lichSu) {}

    /** A review outcome feed derived from PRD audit history, NOT an unread inbox. */
    public record Event(long maLichSuKiemDuyet, long maYeuCau, long maTaiSan,
                        String tenTaiSan, String maHanhDong, String tieuDe,
                        String noiDung, LocalDateTime taoLuc) {}

    public record Page<T>(List<T> content, int page, int size,
                          long totalElements, long totalPages, boolean empty) {}
}
