package com.huebid.backend.account.service;

import java.util.Objects;
import java.math.RoundingMode;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.huebid.backend.account.dto.EkycDraftResponse;
import com.huebid.backend.account.ekyc.EkycVerificationProvider;
import com.huebid.backend.account.entity.NguoiDung;
import com.huebid.backend.account.entity.TrangThaiEkyc;
import com.huebid.backend.account.entity.TrangThaiTaiKhoan;
import com.huebid.backend.account.entity.XacMinhEkyc;
import com.huebid.backend.account.exception.LoginException;
import com.huebid.backend.account.repository.NguoiDungRepository;
import com.huebid.backend.account.repository.XacMinhEkycRepository;
import com.huebid.backend.common.exception.BusinessException;

/** Final short database transaction, after OCR and vendor face verification have completed. */
@Service
public class EkycSubmissionWriter {
    private final NguoiDungRepository users;
    private final XacMinhEkycRepository ekycs;
    private final EkycImageStorage storage;

    public EkycSubmissionWriter(NguoiDungRepository users, XacMinhEkycRepository ekycs,
                                EkycImageStorage storage) {
        this.users = users;
        this.ekycs = ekycs;
        this.storage = storage;
    }

    @Transactional
    public EkycDraftResponse submit(Long userId, Long expectedEkycId,
                                     String originalFront, String originalBack,
                                     EkycVerificationProvider.OcrResult ocr,
                                     EkycVerificationProvider.FaceEvidence face) {
        NguoiDung user = users.findForOtpUpdate(userId).orElseThrow(() ->
                new LoginException(HttpStatus.UNAUTHORIZED, "Khong tim thay tai khoan"));
        if (user.getTrangThaiTaiKhoan() != TrangThaiTaiKhoan.PENDING_EKYC) {
            throw new BusinessException("Tai khoan khong o trang thai cho eKYC");
        }
        XacMinhEkyc current = ekycs.findFirstByMaNguoiDungOrderByNgayTaoDesc(userId)
                .orElseThrow(() -> new BusinessException("Chua co ho so eKYC"));
        if (!Objects.equals(expectedEkycId, current.getMaEkyc())
                || current.getTrangThai() != TrangThaiEkyc.PENDING_EKYC
                || !Objects.equals(originalFront, current.getAnhMatTruocCccd())
                || !Objects.equals(originalBack, current.getAnhMatSauCccd())) {
            throw new BusinessException("Ho so da thay doi trong qua trinh xac minh; vui long thuc hien lai");
        }
        if (ekycs.existsBySoCccdAndMaNguoiDungNot(ocr.soCccd(), userId)) {
            throw new BusinessException("So CCCD da duoc su dung boi tai khoan khac");
        }

        // Store evidence only after successful trusted liveness + face match; the
        // upstream service has already checked result and score >= 80.
        String faceKey = storage.store(userId, new EkycTrustedFaceFile(face.verifiedFaceImage()));
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            storage.deleteQuietly(faceKey);
            throw new IllegalStateException("Giao dich eKYC khong ho tro rollback cleanup");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) storage.deleteQuietly(faceKey);
            }
        });
        try {
            current.setSoCccd(ocr.soCccd());
            current.setAnhKhuonMatLive(faceKey);
            current.setDiemKhopKhuonMat(face.matchScore().setScale(2, RoundingMode.HALF_UP));
            current.setTrangThai(TrangThaiEkyc.EKYC_REVIEWING);
            ekycs.saveAndFlush(current);
            return new EkycDraftResponse(current.getMaEkyc(), current.getTrangThai().name(),
                    true, true, true, false); // da gui; khong the gui lai
        } catch (RuntimeException e) {
            storage.deleteQuietly(faceKey);
            throw e;
        }
    }
}
