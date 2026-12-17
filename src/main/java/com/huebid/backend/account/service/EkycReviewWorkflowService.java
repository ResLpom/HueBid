package com.huebid.backend.account.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.huebid.backend.account.dto.EkycDraftResponse;
import com.huebid.backend.account.dto.EkycFaceSessionResponse;
import com.huebid.backend.account.dto.EkycOcrPreviewResponse;
import com.huebid.backend.account.dto.EkycSubmitRequest;
import com.huebid.backend.account.ekyc.EkycSubmissionPolicy;
import com.huebid.backend.account.ekyc.EkycVerificationProvider;
import com.huebid.backend.account.entity.NguoiDung;
import com.huebid.backend.account.entity.TrangThaiEkyc;
import com.huebid.backend.account.entity.TrangThaiTaiKhoan;
import com.huebid.backend.account.entity.XacMinhEkyc;
import com.huebid.backend.account.exception.LoginException;
import com.huebid.backend.account.repository.NguoiDungRepository;
import com.huebid.backend.account.repository.XacMinhEkycRepository;
import com.huebid.backend.common.exception.BusinessException;

/**
 * Reusable workflow. Vendor calls run OUTSIDE the DB transaction; writer locks user
 * and checks the original draft/photo keys before committing a status transition.
 */
@Service
public class EkycReviewWorkflowService {
    private final NguoiDungRepository users;
    private final XacMinhEkycRepository ekycs;
    private final EkycPrivateImageReader images;
    private final EkycVerificationProvider provider;
    private final EkycSubmissionWriter writer;

    public EkycReviewWorkflowService(NguoiDungRepository users, XacMinhEkycRepository ekycs,
                                     EkycPrivateImageReader images, EkycVerificationProvider provider,
                                     EkycSubmissionWriter writer) {
        this.users = users;
        this.ekycs = ekycs;
        this.images = images;
        this.provider = provider;
        this.writer = writer;
    }

    public EkycOcrPreviewResponse previewOcr(Long userId) {
        DraftFiles d = loadDraft(userId);
        EkycVerificationProvider.OcrResult result = provider.readCccd(userId, d.front(), d.back());
        if (result == null || result.soCccd() == null || result.hoTen() == null || result.ngaySinh() == null) {
            throw new BusinessException("Dich vu OCR khong doc du thong tin; vui long tai anh ro hon");
        }
        return new EkycOcrPreviewResponse(result.soCccd(), result.hoTen(), result.ngaySinh(), true);
    }

    public EkycFaceSessionResponse startFaceSession(Long userId) {
        DraftFiles d = loadDraft(userId);
        EkycVerificationProvider.FaceSession result = provider.startFaceSession(userId, d.digest());
        if (result == null || result.sessionId() == null || result.sessionId().isBlank()
                || result.captureUrl() == null || result.captureUrl().isBlank()) {
            throw new BusinessException("Dich vu khuon mat khong khoi tao duoc phien chup");
        }
        return new EkycFaceSessionResponse(result.sessionId(), result.captureUrl());
    }

    public EkycDraftResponse submit(Long userId, EkycSubmitRequest request) {
        DraftFiles d = loadDraft(userId);
        EkycVerificationProvider.OcrResult ocr = provider.readCccd(userId, d.front(), d.back());
        EkycSubmissionPolicy.requireOcrConfirmation(ocr, request.soCccd(),
                request.hoTen(), request.ngaySinh());
        if (ekycs.existsBySoCccdAndMaNguoiDungNot(ocr.soCccd(), userId)) {
            throw new BusinessException("So CCCD da duoc su dung boi tai khoan khac");
        }
        // Only vendor decides liveness and score. No request field exists for them.
        EkycVerificationProvider.FaceEvidence evidence =
                provider.finishFaceSession(userId, d.digest(), request.faceSessionId());
        EkycSubmissionPolicy.requireTrustedFace(evidence);
        return writer.submit(userId, d.ekycId(), d.frontKey(), d.backKey(), ocr, evidence);
    }

    private DraftFiles loadDraft(Long userId) {
        NguoiDung user = users.findById(userId)
                .orElseThrow(() -> new LoginException(HttpStatus.UNAUTHORIZED, "Khong tim thay tai khoan"));
        if (user.getTrangThaiTaiKhoan() != TrangThaiTaiKhoan.PENDING_EKYC) {
            throw new LoginException(HttpStatus.FORBIDDEN, "Tai khoan khong du dieu kien eKYC");
        }
        XacMinhEkyc draft = ekycs.findFirstByMaNguoiDungOrderByNgayTaoDesc(userId)
                .orElseThrow(() -> new BusinessException("Hay tao ho so eKYC truoc"));
        if (draft.getTrangThai() != TrangThaiEkyc.PENDING_EKYC) {
            throw new BusinessException("Ho so da gui duyet hoac da duoc xu ly");
        }
        if (draft.getAnhMatTruocCccd() == null || draft.getAnhMatSauCccd() == null) {
            throw new BusinessException("Can tai du anh CCCD mat truoc va mat sau");
        }
        byte[] front = images.read(userId, draft.getAnhMatTruocCccd());
        byte[] back = images.read(userId, draft.getAnhMatSauCccd());
        return new DraftFiles(draft.getMaEkyc(), draft.getAnhMatTruocCccd(),
                draft.getAnhMatSauCccd(), front, back, sha256(front, back));
    }

    private String sha256(byte[] front, byte[] back) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(front);
            digest.update((byte) 0);
            digest.update(back);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 khong kha dung", e);
        }
    }

    private record DraftFiles(Long ekycId, String frontKey, String backKey,
                              byte[] front, byte[] back, String digest) { }
}
