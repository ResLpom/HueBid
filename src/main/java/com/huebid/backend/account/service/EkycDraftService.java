package com.huebid.backend.account.service;

import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import com.huebid.backend.account.dto.EkycDraftResponse;
import com.huebid.backend.account.entity.NguoiDung;
import com.huebid.backend.account.entity.TrangThaiEkyc;
import com.huebid.backend.account.entity.TrangThaiTaiKhoan;
import com.huebid.backend.account.entity.XacMinhEkyc;
import com.huebid.backend.account.exception.LoginException;
import com.huebid.backend.account.repository.NguoiDungRepository;
import com.huebid.backend.account.repository.XacMinhEkycRepository;
import com.huebid.backend.common.exception.BusinessException;

@Service
public class EkycDraftService {
    private final NguoiDungRepository users;
    private final XacMinhEkycRepository ekycs;
    private final EkycImageStorage storage;

    public EkycDraftService(NguoiDungRepository users,
                            XacMinhEkycRepository ekycs,
                            EkycImageStorage storage) {
        this.users = users;
        this.ekycs = ekycs;
        this.storage = storage;
    }

    @Transactional(readOnly = true)
    public EkycDraftResponse current(Long userId) {
        ensureReadableUser(userId);
        return ekycs.findFirstByMaNguoiDungOrderByNgayTaoDesc(userId)
                .map(this::toResponse).orElse(null);
    }

    @Transactional
    public EkycDraftResponse createOrOpenDraft(Long userId) {
        lockAndVerifyUser(userId);
        Optional<XacMinhEkyc> current = ekycs.findFirstByMaNguoiDungOrderByNgayTaoDesc(userId);
        if (current.isPresent()) {
            XacMinhEkyc item = current.get();
            if (item.getTrangThai() == TrangThaiEkyc.PENDING_EKYC) return toResponse(item);
            if (item.getTrangThai() == TrangThaiEkyc.EKYC_REVIEWING
                    || item.getTrangThai() == TrangThaiEkyc.APPROVED) {
                throw new BusinessException("Hồ sơ đã gửi duyệt hoặc đã được phê duyệt");
            }
            // Previous REJECTED case is retained for audit; create a fresh draft.
        }
        XacMinhEkyc newDraft = new XacMinhEkyc();
        newDraft.setMaNguoiDung(userId);
        newDraft.setTrangThai(TrangThaiEkyc.PENDING_EKYC);
        return toResponse(ekycs.saveAndFlush(newDraft));
    }

    @Transactional
    public EkycDraftResponse uploadImage(Long userId, String side, MultipartFile file) {
        lockAndVerifyUser(userId);
        if (!"front".equals(side) && !"back".equals(side)) {
            throw new BusinessException("Loại ảnh phải là front hoặc back");
        }
        XacMinhEkyc draft = ekycs.findFirstByMaNguoiDungOrderByNgayTaoDesc(userId)
                .orElseThrow(() -> new BusinessException("Hãy tạo hồ sơ nháp eKYC trước"));
        if (draft.getTrangThai() != TrangThaiEkyc.PENDING_EKYC) {
            throw new BusinessException("Không thể thay đổi hồ sơ đã gửi hoặc đã xử lý");
        }
        String previous = "front".equals(side)
                ? draft.getAnhMatTruocCccd() : draft.getAnhMatSauCccd();
        String next = storage.store(userId, file);
        try {
            if ("front".equals(side)) draft.setAnhMatTruocCccd(next);
            else draft.setAnhMatSauCccd(next);
            ekycs.saveAndFlush(draft);
            // On rollback discard newly written file; on commit remove replaced file.
            if (!TransactionSynchronizationManager.isSynchronizationActive()) {
                throw new IllegalStateException("Transaction synchronization is required for eKYC upload");
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_COMMITTED) storage.deleteQuietly(previous);
                    else storage.deleteQuietly(next);
                }
            });
            return toResponse(draft);
        } catch (RuntimeException ex) {
            storage.deleteQuietly(next);
            throw ex;
        }
    }

    private NguoiDung lockAndVerifyUser(Long userId) {
        NguoiDung user = users.findForOtpUpdate(userId)
                .orElseThrow(() -> new LoginException(HttpStatus.UNAUTHORIZED, "Tài khoản không tồn tại"));
        ensureStatus(user);
        return user;
    }

    private void ensureReadableUser(Long userId) {
        NguoiDung user = users.findById(userId)
                .orElseThrow(() -> new LoginException(HttpStatus.UNAUTHORIZED, "Tài khoản không tồn tại"));
        if (user.getTrangThaiTaiKhoan() != TrangThaiTaiKhoan.PENDING_EKYC
                && user.getTrangThaiTaiKhoan() != TrangThaiTaiKhoan.ACTIVE) {
            throw new LoginException(HttpStatus.FORBIDDEN, "Tài khoản không được truy cập hồ sơ eKYC");
        }
    }

    private void ensureStatus(NguoiDung user) {
        if (user.getTrangThaiTaiKhoan() != TrangThaiTaiKhoan.PENDING_EKYC) {
            throw new LoginException(HttpStatus.FORBIDDEN,
                    "Chỉ tài khoản đã xác minh OTP và đang chờ eKYC mới được tạo hồ sơ");
        }
    }

    private EkycDraftResponse toResponse(XacMinhEkyc value) {
        return new EkycDraftResponse(
                value.getMaEkyc(), value.getTrangThai().name(),
                value.getAnhMatTruocCccd() != null,
                value.getAnhMatSauCccd() != null,
                value.getAnhKhuonMatLive() != null,
                false // OCR, liveness and face matching have NOT been integrated.
        );
    }
}
