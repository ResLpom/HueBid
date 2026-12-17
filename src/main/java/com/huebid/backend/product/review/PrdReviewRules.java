package com.huebid.backend.product.review;

import com.huebid.backend.product.draft.SellerDraftRequest;
import com.huebid.backend.product.draft.SellerDraftRules;
import java.math.BigDecimal;

/** Domain-only validation, with no Spring dependencies; easily unit-tested. */
public final class PrdReviewRules {
    private PrdReviewRules() {}

    public static void requireSubmittableStatus(String status) {
        if (!"DRAFT".equals(status) && !"NEED_SUPPLEMENT".equals(status))
            throw new IllegalArgumentException("Chi duoc gui ban DRAFT hoac NEED_SUPPLEMENT");
    }

    public static void requirePending(String status) {
        if (!"PENDING_REVIEW".equals(status))
            throw new IllegalArgumentException("Yeu cau khong con cho duyet; can tai lai trang thai");
    }

    public static void validateSubmit(SellerDraftRequest r, long imageCount, long documentCount,
                                      boolean requireDocument) {
        SellerDraftRules.validate(r);
        required("Mo ta", r.moTa());
        required("Tinh trang tai san", r.tinhTrangTaiSan());
        positive("Gia khoi diem", r.giaKhoiDiem());
        positive("Gia du tru", r.giaDuTru());
        positive("Buoc gia", r.buocGia());
        positive("Tien coc de xuat", r.tienCocDeXuat());
        if (r.giaDuTru().compareTo(r.giaKhoiDiem()) < 0)
            throw new IllegalArgumentException("Gia du tru phai >= gia khoi diem");
        if (imageCount < 1) throw new IllegalArgumentException("Can it nhat 1 anh IMAGE");
        if (requireDocument && documentCount < 1)
            throw new IllegalArgumentException("Can it nhat 1 ho so DOCUMENT truoc khi gui duyet");
    }

    public static String requireReason(String reason) {
        if (reason == null || reason.isBlank() || reason.trim().length() > 1000)
            throw new IllegalArgumentException("Ly do/noi dung bat buoc, toi da 1000 ky tu");
        return reason.trim();
    }

    public static String approvalNote(PrdReviewDto.Decision decision) {
        if (decision == null || !Boolean.TRUE.equals(decision.daKiemTraHoSo()))
            throw new IllegalArgumentException("ADMIN phai xac nhan da kiem tra ho so");
        String note = decision.ghiChu() == null ? "" : decision.ghiChu().trim();
        if (note.length() > 1000) throw new IllegalArgumentException("Ghi chu toi da 1000 ky tu");
        return note;
    }

    private static void required(String label, String str) {
        if (str == null || str.isBlank()) throw new IllegalArgumentException(label + " bat buoc");
    }
    private static void positive(String label, BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.stripTrailingZeros().scale() > 0
                || value.compareTo(new BigDecimal("9999999999999999999")) > 0)
            throw new IllegalArgumentException(label + " phai la so nguyen duong hop le");
    }
}
