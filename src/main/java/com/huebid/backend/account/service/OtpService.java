package com.huebid.backend.account.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.huebid.backend.account.dto.GuiOtpDangKyRequest;
import com.huebid.backend.account.dto.OtpResponse;
import com.huebid.backend.account.dto.XacMinhOtpDangKyRequest;
import com.huebid.backend.account.entity.KenhGuiOtp;
import com.huebid.backend.account.entity.MucDichOtp;
import com.huebid.backend.account.entity.NguoiDung;
import com.huebid.backend.account.entity.NhatKyOtp;
import com.huebid.backend.account.entity.TrangThaiOtp;
import com.huebid.backend.account.entity.TrangThaiTaiKhoan;
import com.huebid.backend.account.repository.NguoiDungRepository;
import com.huebid.backend.account.repository.NhatKyOtpRepository;
import com.huebid.backend.common.exception.BusinessException;
import com.huebid.backend.common.exception.ResourceNotFoundException;

@Service
public class OtpService {

    // Security defaults for this step; confirm final values in SRS before release.
    private static final int OTP_TTL_SECONDS = 180;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_VERIFY_ATTEMPTS = 5;

    private final SecureRandom secureRandom = new SecureRandom();
    private final NhatKyOtpRepository otpRepository;
    private final NguoiDungRepository nguoiDungRepository;
    private final PasswordEncoder passwordEncoder;
    private final OtpSender otpSender;

    public OtpService(NhatKyOtpRepository otpRepository,
                      NguoiDungRepository nguoiDungRepository,
                      PasswordEncoder passwordEncoder,
                      OtpSender otpSender) {
        this.otpRepository = otpRepository;
        this.nguoiDungRepository = nguoiDungRepository;
        this.passwordEncoder = passwordEncoder;
        this.otpSender = otpSender;
    }

    @Transactional
    public OtpResponse guiOtpDangKy(GuiOtpDangKyRequest request) {
        NguoiDung nguoiDung = nguoiDungRepository
                .findForOtpUpdate(request.maNguoiDung())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
        yeuCauChuaXacMinh(nguoiDung);

        String thongTinLienHe = layThongTinLienHe(nguoiDung, request.kenhGui());
        LocalDateTime now = nowUtc();

        otpRepository.findFirstByMaNguoiDungAndMucDichOrderByTaoLucDesc(
                nguoiDung.getMaNguoiDung(), MucDichOtp.REGISTRATION
        ).ifPresent(ganNhat -> {
            if (now.isBefore(ganNhat.getTaoLuc().plusSeconds(RESEND_COOLDOWN_SECONDS))) {
                throw new BusinessException("Vui lòng chờ 60 giây trước khi gửi lại OTP");
            }
        });

        // Never delete old OTP rows: they are part of the audit trail.
        List<NhatKyOtp> dangCho = otpRepository.findAllByMaNguoiDungAndMucDichAndTrangThai(
                nguoiDung.getMaNguoiDung(), MucDichOtp.REGISTRATION, TrangThaiOtp.PENDING
        );
        for (NhatKyOtp old : dangCho) {
            old.setTrangThai(now.isBefore(old.getThoiGianHetHan())
                    ? TrangThaiOtp.CANCELLED : TrangThaiOtp.EXPIRED);
        }
        otpRepository.saveAll(dangCho);

        String maOtp = taoMaOtp();
        LocalDateTime expiresAt = now.plusSeconds(OTP_TTL_SECONDS);
        NhatKyOtp log = NhatKyOtp.builder()
                .maNguoiDung(nguoiDung.getMaNguoiDung())
                .mucDich(MucDichOtp.REGISTRATION)
                .kenhGui(request.kenhGui())
                .thongTinLienHe(thongTinLienHe)
                .maOtpBam(passwordEncoder.encode(maOtp))
                .trangThai(TrangThaiOtp.PENDING)
                .soLanThu(0)
                .thoiGianHetHan(expiresAt)
                .taoLuc(now)
                .build();
        otpRepository.saveAndFlush(log);
        otpSender.send(request.kenhGui(), thongTinLienHe, maOtp);
        return new OtpResponse("OTP đã được gửi", expiresAt);
    }

    // BusinessException must NOT roll back updates for failed/expired OTP.
    // Other runtime exceptions still roll back the transaction as usual.
    @Transactional(noRollbackFor = BusinessException.class)
    public void xacMinhOtpDangKy(XacMinhOtpDangKyRequest request) {
        NguoiDung nguoiDung = nguoiDungRepository
                .findForOtpUpdate(request.maNguoiDung())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
        yeuCauChuaXacMinh(nguoiDung);

        NhatKyOtp otp = otpRepository
                .findFirstByMaNguoiDungAndMucDichAndTrangThaiOrderByTaoLucDesc(
                        request.maNguoiDung(), MucDichOtp.REGISTRATION, TrangThaiOtp.PENDING
                )
                .orElseThrow(() -> new BusinessException("Không có OTP hợp lệ đang chờ xác minh"));

        LocalDateTime now = nowUtc();
        if (!now.isBefore(otp.getThoiGianHetHan())) {
            otp.setTrangThai(TrangThaiOtp.EXPIRED);
            otpRepository.save(otp);
            throw new BusinessException("Mã OTP đã hết hạn");
        }

        int soLanThu = otp.getSoLanThu() + 1;
        otp.setSoLanThu(soLanThu);
        if (!passwordEncoder.matches(request.maOtp(), otp.getMaOtpBam())) {
            if (soLanThu >= MAX_VERIFY_ATTEMPTS) {
                otp.setTrangThai(TrangThaiOtp.CANCELLED);
                otpRepository.save(otp);
                throw new BusinessException("OTP sai quá 5 lần; vui lòng yêu cầu mã mới");
            }
            otpRepository.save(otp);
            throw new BusinessException("Mã OTP không chính xác");
        }

        otp.setTrangThai(TrangThaiOtp.VERIFIED);
        otp.setThoiGianXacMinh(now);
        otpRepository.save(otp);
        nguoiDung.setTrangThaiTaiKhoan(TrangThaiTaiKhoan.PENDING_EKYC);
        nguoiDungRepository.save(nguoiDung);
    }

    private void yeuCauChuaXacMinh(NguoiDung nguoiDung) {
        if (nguoiDung.getTrangThaiTaiKhoan() != TrangThaiTaiKhoan.UNVERIFIED) {
            throw new BusinessException("Tài khoản đã xác minh OTP hoặc không hợp lệ");
        }
    }

    private LocalDateTime nowUtc() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private String taoMaOtp() {
        return String.format("%06d", secureRandom.nextInt(1_000_000));
    }

    private String layThongTinLienHe(NguoiDung nguoiDung, KenhGuiOtp kenhGui) {
        if (kenhGui == KenhGuiOtp.EMAIL) {
            if (nguoiDung.getEmail() == null || nguoiDung.getEmail().isBlank()) {
                throw new BusinessException("Tài khoản chưa có Email");
            }
            return nguoiDung.getEmail();
        }
        if (nguoiDung.getSoDienThoai() == null || nguoiDung.getSoDienThoai().isBlank()) {
            throw new BusinessException("Tài khoản chưa có số điện thoại");
        }
        return nguoiDung.getSoDienThoai();
    }
}
