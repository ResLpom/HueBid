package com.huebid.backend.account.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.huebid.backend.account.dto.CapNhatHoSoRequest;
import com.huebid.backend.account.dto.GuiOtpThayDoiSoDienThoaiRequest;
import com.huebid.backend.account.dto.OtpResponse;
import com.huebid.backend.account.dto.XacMinhOtpThayDoiSoDienThoaiRequest;
import com.huebid.backend.account.entity.HoSoNguoiDung;
import com.huebid.backend.account.entity.KenhGuiOtp;
import com.huebid.backend.account.entity.MucDichOtp;
import com.huebid.backend.account.entity.NguoiDung;
import com.huebid.backend.account.entity.NhatKyOtp;
import com.huebid.backend.account.entity.TrangThaiOtp;
import com.huebid.backend.account.entity.TrangThaiTaiKhoan;
import com.huebid.backend.account.repository.HoSoNguoiDungRepository;
import com.huebid.backend.account.repository.NguoiDungRepository;
import com.huebid.backend.account.repository.NhatKyOtpRepository;
import com.huebid.backend.common.exception.BusinessException;
import com.huebid.backend.common.exception.ResourceNotFoundException;

@Service
public class AccountProfileService {
    private static final int OTP_TTL_SECONDS = 180;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_VERIFY_ATTEMPTS = 5;

    private final SecureRandom random = new SecureRandom();
    private final NguoiDungRepository users;
    private final HoSoNguoiDungRepository profiles;
    private final NhatKyOtpRepository otpRepository;
    private final PasswordEncoder passwordEncoder;
    private final OtpSender otpSender;

    public AccountProfileService(NguoiDungRepository users,
                                 HoSoNguoiDungRepository profiles,
                                 NhatKyOtpRepository otpRepository,
                                 PasswordEncoder passwordEncoder,
                                 OtpSender otpSender) {
        this.users = users;
        this.profiles = profiles;
        this.otpRepository = otpRepository;
        this.passwordEncoder = passwordEncoder;
        this.otpSender = otpSender;
    }

    @Transactional
    public void updateProfile(long userId, CapNhatHoSoRequest request) {
        NguoiDung user = users.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản"));
        ensureCanEdit(user);
        HoSoNguoiDung profile = profiles.findById(userId).orElse(null);
        String fullName = clean(request.hoTen());
        if (profile == null) {
            if (fullName == null) {
                throw new BusinessException("Hồ sơ chưa có họ tên. Vui lòng nhập họ tên để tạo hồ sơ cá nhân.");
            }
            profile = HoSoNguoiDung.builder()
                    .maNguoiDung(userId)
                    .hoTen(fullName)
                    .build();
        } else if (fullName != null) {
            profile.setHoTen(fullName);
        }
        if (request.diaChiGiaoHang() != null) {
            profile.setDiaChiGiaoHang(clean(request.diaChiGiaoHang()));
        }
        // ACC-UC04 / ACC-BR-05: Bank information is optional, but if any field is
        // supplied, the entire bank account must be provided together. Empty fields
        // explicitly clear a previously linked account.
        if (request.tenNganHang() != null || request.soTaiKhoanNganHang() != null
                || request.tenChuTaiKhoan() != null) {
            String bank = clean(request.tenNganHang());
            String number = clean(request.soTaiKhoanNganHang());
            String holder = clean(request.tenChuTaiKhoan());
            if (bank != null || number != null || holder != null) {
                if (bank == null || number == null || holder == null) {
                    throw new BusinessException("Vui lòng nhập đủ tên ngân hàng, số tài khoản và tên chủ tài khoản.");
                }
                if (!number.matches("[0-9]{6,30}")) {
                    throw new BusinessException("Số tài khoản ngân hàng phải có 6-30 chữ số, không có ký tự khác.");
                }
                if (!bank.matches("[\\p{L}0-9 .&()\\-]{2,150}")) {
                    throw new BusinessException("Tên ngân hàng không hợp lệ.");
                }
                if (!holder.matches("[\\p{L} .'-]{2,150}")) {
                    throw new BusinessException("Tên chủ tài khoản không hợp lệ.");
                }
            }
            profile.setTenNganHang(bank);
            profile.setSoTaiKhoanNganHang(number);
            profile.setTenChuTaiKhoan(holder);
        }
        profiles.saveAndFlush(profile);
    }

    @Transactional
    public OtpResponse sendPhoneChangeOtp(long userId, GuiOtpThayDoiSoDienThoaiRequest request) {
        NguoiDung user = users.findForOtpUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản"));
        ensureCanEdit(user);
        String phone = request.soDienThoai().trim();
        // Also allow verifying the EXISTING number: registration only collected it,
        // it did not necessarily prove possession via a real SMS OTP.
        if (users.findBySoDienThoai(phone).filter(other ->
                !other.getMaNguoiDung().equals(userId)).isPresent()) {
            throw new BusinessException("Số điện thoại đã được sử dụng bởi tài khoản khác.");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        otpRepository.findFirstByMaNguoiDungAndMucDichOrderByTaoLucDesc(userId, MucDichOtp.PHONE_CHANGE)
                .ifPresent(last -> {
                    if (now.isBefore(last.getTaoLuc().plusSeconds(RESEND_COOLDOWN_SECONDS))) {
                        throw new BusinessException("Vui lòng chờ 60 giây trước khi gửi lại OTP.");
                    }
                });

        List<NhatKyOtp> pending = otpRepository.findAllByMaNguoiDungAndMucDichAndTrangThai(
                userId, MucDichOtp.PHONE_CHANGE, TrangThaiOtp.PENDING);
        for (NhatKyOtp old : pending) {
            old.setTrangThai(now.isBefore(old.getThoiGianHetHan())
                    ? TrangThaiOtp.CANCELLED : TrangThaiOtp.EXPIRED);
        }
        otpRepository.saveAll(pending);

        String code = String.format("%06d", random.nextInt(1_000_000));
        LocalDateTime expiresAt = now.plusSeconds(OTP_TTL_SECONDS);
        NhatKyOtp log = NhatKyOtp.builder()
                .maNguoiDung(userId)
                .mucDich(MucDichOtp.PHONE_CHANGE)
                .kenhGui(KenhGuiOtp.SMS)
                .thongTinLienHe(phone)
                .maOtpBam(passwordEncoder.encode(code))
                .trangThai(TrangThaiOtp.PENDING)
                .soLanThu(0)
                .thoiGianHetHan(expiresAt)
                .taoLuc(now)
                .build();
        otpRepository.saveAndFlush(log);
        otpSender.send(KenhGuiOtp.SMS, phone, code);
        return new OtpResponse("OTP xác minh số điện thoại mới đã được gửi", expiresAt);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public void verifyPhoneChangeOtp(long userId, XacMinhOtpThayDoiSoDienThoaiRequest request) {
        NguoiDung user = users.findForOtpUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản"));
        ensureCanEdit(user);
        String phone = request.soDienThoai().trim();
        NhatKyOtp otp = otpRepository
                .findFirstByMaNguoiDungAndMucDichAndTrangThaiOrderByTaoLucDesc(
                        userId, MucDichOtp.PHONE_CHANGE, TrangThaiOtp.PENDING)
                .orElseThrow(() -> new BusinessException("Không có OTP đổi số điện thoại đang chờ xác minh."));
        if (!phone.equals(otp.getThongTinLienHe())) {
            throw new BusinessException("Số điện thoại không khớp với yêu cầu gửi OTP gần nhất.");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (!now.isBefore(otp.getThoiGianHetHan())) {
            otp.setTrangThai(TrangThaiOtp.EXPIRED);
            otpRepository.save(otp);
            throw new BusinessException("OTP đã hết hạn. Vui lòng gửi mã mới.");
        }
        int attempts = otp.getSoLanThu() + 1;
        otp.setSoLanThu(attempts);
        if (!passwordEncoder.matches(request.maOtp(), otp.getMaOtpBam())) {
            if (attempts >= MAX_VERIFY_ATTEMPTS) otp.setTrangThai(TrangThaiOtp.CANCELLED);
            otpRepository.save(otp);
            throw new BusinessException(attempts >= MAX_VERIFY_ATTEMPTS
                    ? "OTP sai quá 5 lần. Vui lòng gửi mã mới."
                    : "Mã OTP không chính xác.");
        }
        if (users.findBySoDienThoai(phone).filter(other ->
                !other.getMaNguoiDung().equals(userId)).isPresent()) {
            otp.setTrangThai(TrangThaiOtp.CANCELLED);
            otpRepository.save(otp);
            throw new BusinessException("Số điện thoại vừa được tài khoản khác đăng ký. Vui lòng dùng số khác.");
        }
        otp.setTrangThai(TrangThaiOtp.VERIFIED);
        otp.setThoiGianXacMinh(now);
        otpRepository.save(otp);
        user.setSoDienThoai(phone);
        users.saveAndFlush(user);
    }

    private void ensureCanEdit(NguoiDung user) {
        if (user.getTrangThaiTaiKhoan() == TrangThaiTaiKhoan.LOCKED
                || user.getTrangThaiTaiKhoan() == TrangThaiTaiKhoan.UNVERIFIED) {
            throw new BusinessException("Tài khoản hiện không được phép cập nhật hồ sơ.");
        }
    }

    private String clean(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
