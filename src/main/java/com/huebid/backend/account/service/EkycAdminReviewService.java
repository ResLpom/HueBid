package com.huebid.backend.account.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.math.BigDecimal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.huebid.backend.account.dto.EkycAdminDetail;
import com.huebid.backend.account.dto.EkycAdminListItem;
import com.huebid.backend.account.ekyc.EkycAdminReviewPolicy;
import com.huebid.backend.account.entity.NguoiDung;
import com.huebid.backend.account.entity.TrangThaiEkyc;
import com.huebid.backend.account.entity.TrangThaiTaiKhoan;
import com.huebid.backend.account.entity.XacMinhEkyc;
import com.huebid.backend.account.repository.EkycAdminReviewRepository;
import com.huebid.backend.account.repository.NguoiDungRepository;
import com.huebid.backend.common.exception.BusinessException;
import com.huebid.backend.common.exception.ResourceNotFoundException;

@Service
public class EkycAdminReviewService {
    private final EkycAdminAuthorization authorization;
    private final EkycAdminReviewRepository reviews;
    private final NguoiDungRepository users;
    private final EkycPrivateImageReader reader;
    private final EkycApprovedRoleService approvedRoles;

    public EkycAdminReviewService(EkycAdminAuthorization authorization,
                                  EkycAdminReviewRepository reviews,
                                  NguoiDungRepository users, EkycPrivateImageReader reader,
                                  EkycApprovedRoleService approvedRoles) {
        this.authorization = authorization;
        this.reviews = reviews;
        this.users = users;
        this.reader = reader;
        this.approvedRoles = approvedRoles;
    }

    @Transactional(readOnly = true)
    public Page<EkycAdminListItem> queue(Long adminId, int page, int size) {
        authorization.requireActiveAdmin(adminId);
        if (page < 0 || size < 1 || size > 50) {
            throw new BusinessException("page >= 0 va 1 <= size <= 50");
        }
        return reviews.findByTrangThai(TrangThaiEkyc.EKYC_REVIEWING,
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "ngayTao")))
                .map(e -> new EkycAdminListItem(e.getMaEkyc(), e.getMaNguoiDung(),
                        e.getTrangThai().name(),
                        e.getAnhMatTruocCccd() != null && e.getAnhMatSauCccd() != null,
                        e.getAnhKhuonMatLive() != null, e.getNgayTao()));
    }

    @Transactional(readOnly = true)
    public EkycAdminDetail detail(Long adminId, Long ekycId) {
        authorization.requireActiveAdmin(adminId);
        return toDetail(find(ekycId));
    }

    @Transactional(readOnly = true)
    public EkycAdminImage image(Long adminId, Long ekycId, String side) {
        authorization.requireActiveAdmin(adminId);
        XacMinhEkyc e = find(ekycId);
        String key = switch (side) {
            case "front" -> e.getAnhMatTruocCccd();
            case "back" -> e.getAnhMatSauCccd();
            case "face" -> e.getAnhKhuonMatLive();
            default -> throw new BusinessException("Loai anh phai la front, back hoac face");
        };
        if (key == null) throw new ResourceNotFoundException("Ho so chua co anh yeu cau");
        byte[] bytes = reader.read(e.getMaNguoiDung(), key);
        String contentType = key.endsWith(".png") ? "image/png" : "image/jpeg";
        return new EkycAdminImage(contentType, bytes);
    }

    /** Lock user first, then review row, so two ADMIN cannot decide concurrently. */
    @Transactional
    public EkycAdminDetail approve(Long adminId, Long ekycId) {
        authorization.requireActiveAdmin(adminId);
        XacMinhEkyc snapshot = find(ekycId);
        if (adminId.equals(snapshot.getMaNguoiDung())) {
            throw new BusinessException("ADMIN khong duoc tu duyet ho so cua chinh minh");
        }
        NguoiDung user = users.findForOtpUpdate(snapshot.getMaNguoiDung())
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay tai khoan nop ho so"));
        XacMinhEkyc e = reviews.lockForReview(ekycId)
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay ho so eKYC"));
        checkOwnerAndState(user, e, snapshot.getMaNguoiDung());
        EkycAdminReviewPolicy.requireApprovalEvidence(e.getTrangThai().name(), e.getSoCccd(),
                e.getAnhMatTruocCccd(), e.getAnhMatSauCccd(),
                e.getAnhKhuonMatLive(), e.getDiemKhopKhuonMat());
        e.setTrangThai(TrangThaiEkyc.APPROVED);
        e.setMaAdminKiemDuyet(adminId);
        e.setLyDoTuChoi(null);
        e.setNgayKiemDuyet(LocalDateTime.now(ZoneOffset.UTC));
        user.setTrangThaiTaiKhoan(TrangThaiTaiKhoan.ACTIVE);
        reviews.saveAndFlush(e);
        users.saveAndFlush(user);
        // Atomic with APPROVED and ACTIVE; rollback all if role provisioning fails.
        approvedRoles.grantBidderAndSeller(user.getMaNguoiDung(), adminId);
        return toDetail(e);
    }

    @Transactional
    public EkycAdminDetail reject(Long adminId, Long ekycId, String reason) {
        authorization.requireActiveAdmin(adminId);
        String validatedReason = EkycAdminReviewPolicy.validateRejectionReason(reason);
        XacMinhEkyc snapshot = find(ekycId);
        if (adminId.equals(snapshot.getMaNguoiDung())) {
            throw new BusinessException("ADMIN khong duoc tu xu ly ho so cua chinh minh");
        }
        NguoiDung user = users.findForOtpUpdate(snapshot.getMaNguoiDung())
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay tai khoan nop ho so"));
        XacMinhEkyc e = reviews.lockForReview(ekycId)
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay ho so eKYC"));
        checkOwnerAndState(user, e, snapshot.getMaNguoiDung());
        if (e.getTrangThai() != TrangThaiEkyc.EKYC_REVIEWING) {
            throw new BusinessException("Chi ho so dang cho duyet moi duoc tu choi");
        }
        e.setTrangThai(TrangThaiEkyc.REJECTED);
        e.setLyDoTuChoi(validatedReason);
        e.setMaAdminKiemDuyet(adminId);
        e.setNgayKiemDuyet(LocalDateTime.now(ZoneOffset.UTC));
        reviews.saveAndFlush(e);
        // User remains PENDING_EKYC and can create a NEW draft via C1.
        return toDetail(e);
    }

    private void checkOwnerAndState(NguoiDung user, XacMinhEkyc e, Long originalOwnerId) {
        if (!user.getMaNguoiDung().equals(originalOwnerId)
                || !e.getMaNguoiDung().equals(originalOwnerId)) {
            throw new BusinessException("Chu ho so da thay doi");
        }
        if (user.getTrangThaiTaiKhoan() != TrangThaiTaiKhoan.PENDING_EKYC) {
            throw new BusinessException("Tai khoan khong o trang thai cho duyet eKYC");
        }
    }

    private XacMinhEkyc find(Long ekycId) {
        return reviews.findById(ekycId)
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay ho so eKYC"));
    }

    private EkycAdminDetail toDetail(XacMinhEkyc e) {
        return new EkycAdminDetail(e.getMaEkyc(), e.getMaNguoiDung(), e.getTrangThai().name(),
                e.getSoCccd(), e.getDiemKhopKhuonMat(), e.getAnhMatTruocCccd() != null,
                e.getAnhMatSauCccd() != null, e.getAnhKhuonMatLive() != null,
                e.getLyDoTuChoi(), e.getMaAdminKiemDuyet(), e.getNgayKiemDuyet(), e.getNgayTao());
    }

    public record EkycAdminImage(String contentType, byte[] bytes) { }
}
