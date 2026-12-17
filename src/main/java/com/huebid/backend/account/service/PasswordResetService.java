package com.huebid.backend.account.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.huebid.backend.account.dto.PasswordResetSendRequest;
import com.huebid.backend.account.dto.PasswordResetConfirmRequest;
import com.huebid.backend.account.entity.*;
import com.huebid.backend.account.repository.*;
import com.huebid.backend.common.exception.BusinessException;

/** Account recovery OTP: single-use, hashed, bound to the exact verified channel.
 * A successful reset increments credentialVersion, invalidating every existing JWT. */
@Service
public class PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final String GENERIC_SENT = "Nếu thông tin tài khoản hợp lệ, mã OTP đã được gửi đến kênh được chọn.";
    private static final String GENERIC_INVALID = "OTP không hợp lệ hoặc đã hết hạn. Vui lòng thử lại.";
    private static final int TTL = 180;
    private static final int RESEND_SECONDS = 60;
    private static final int MAX_TRIES = 5;

    private final NguoiDungRepository users;
    private final XacMinhEkycRepository ekyc;
    private final NhatKyOtpRepository otps;
    private final PasswordEncoder encoder;
    private final OtpSender sender;
    private final TwilioSmsGateway sms;
    private final PasswordResetThrottle throttle;
    private final String smtpFrom;
    private final boolean demoEmailOtp;
    private final String serverAddress;
    private final boolean devProfile;
    private final SecureRandom secureRandom=new SecureRandom();

    public PasswordResetService(NguoiDungRepository users,XacMinhEkycRepository ekyc,
             NhatKyOtpRepository otps,PasswordEncoder encoder,OtpSender sender,
             TwilioSmsGateway sms,PasswordResetThrottle throttle,
             @Value("${huebid.otp.from:}") String smtpFrom,
             @Value("${huebid.otp.dev-log-enabled:false}") boolean demoEmailOtp,
             @Value("${server.address:}") String serverAddress,
             Environment environment){
        this.users=users;this.ekyc=ekyc;this.otps=otps;this.encoder=encoder;
        this.sender=sender;this.sms=sms;this.throttle=throttle;
        this.smtpFrom=smtpFrom.trim();this.demoEmailOtp=demoEmailOtp;
        this.serverAddress=serverAddress.trim();
        this.devProfile=environment.acceptsProfiles(Profiles.of("dev"));
    }

    public Map<String,Boolean> capabilities(){
        boolean localDebugEmail = demoEmailOtp && devProfile
                && ("localhost".equalsIgnoreCase(serverAddress) || "127.0.0.1".equals(serverAddress));
        return Map.of(
                "emailAvailable", !smtpFrom.isBlank() || localDebugEmail,
                "smsAvailable", sms.configured(),
                "emailDemoMode", localDebugEmail,
                "smsDemoMode", sms.demoConsoleMode()
        );
    }

    @Transactional
    public String request(PasswordResetSendRequest input){
        String id=normalize(input.emailHoacSoDienThoai());
        KenhGuiOtp channel=input.kenhGui();
        if(channel==null||!validIdentifier(id,channel)) return GENERIC_SENT;
        if(!throttle.accept(id)) return GENERIC_SENT; // constant non-disclosing response
        Optional<NguoiDung> candidate=lookup(id,channel);
        if(candidate.isEmpty()) return GENERIC_SENT;
        var user=users.findForOtpUpdate(candidate.get().getMaNguoiDung()).orElse(null);
        if(user==null||!eligible(user,channel,id))return GENERIC_SENT;
        var now=LocalDateTime.now(ZoneOffset.UTC);
        var last=otps.findFirstByMaNguoiDungAndMucDichOrderByTaoLucDesc(
                    user.getMaNguoiDung(),MucDichOtp.PASSWORD_RESET);
        if(last.isPresent()&&now.isBefore(last.get().getTaoLuc().plusSeconds(RESEND_SECONDS)))
            return GENERIC_SENT;
        List<NhatKyOtp> pending=otps.findAllByMaNguoiDungAndMucDichAndTrangThai(
                    user.getMaNguoiDung(),MucDichOtp.PASSWORD_RESET,TrangThaiOtp.PENDING);
        for(var old:pending)
            old.setTrangThai(now.isBefore(old.getThoiGianHetHan())?TrangThaiOtp.CANCELLED:TrangThaiOtp.EXPIRED);
        otps.saveAll(pending);
        String code=String.format("%06d",secureRandom.nextInt(1_000_000));
        NhatKyOtp record=NhatKyOtp.builder().maNguoiDung(user.getMaNguoiDung())
            .mucDich(MucDichOtp.PASSWORD_RESET).kenhGui(channel)
            .thongTinLienHe(id).maOtpBam(encoder.encode(code))
            .trangThai(TrangThaiOtp.PENDING).soLanThu(0)
            .thoiGianHetHan(now.plusSeconds(TTL)).taoLuc(now).build();
        otps.saveAndFlush(record);
        try {
            sender.send(channel,id,code);
        } catch (RuntimeException failed) {
            // Keep the public response non-disclosing, but make a delivery failure
            // diagnosable by the local operator. Never log the OTP or recipient here.
            log.warn("Password reset OTP delivery failed. channel={}, exception={}",
                    channel, failed.getClass().getSimpleName());
            record.setTrangThai(TrangThaiOtp.CANCELLED);
            otps.save(record);
        }
        return GENERIC_SENT;
    }

    @Transactional(noRollbackFor=BusinessException.class)
    public void confirm(PasswordResetConfirmRequest input){
        String id=normalize(input.emailHoacSoDienThoai());
        KenhGuiOtp channel=input.kenhGui();
        if(!input.matKhauMoi().equals(input.nhapLaiMatKhau()))
            throw new BusinessException("Nhập lại mật khẩu chưa khớp.");
        if(channel==null||!validIdentifier(id,channel))throw new BusinessException(GENERIC_INVALID);
        var lookup=lookup(id,channel);
        if(lookup.isEmpty())throw new BusinessException(GENERIC_INVALID);
        var user=users.findForOtpUpdate(lookup.get().getMaNguoiDung()).orElse(null);
        if(user==null||!eligible(user,channel,id))throw new BusinessException(GENERIC_INVALID);
        var opt=otps.findFirstByMaNguoiDungAndMucDichAndTrangThaiOrderByTaoLucDesc(
                  user.getMaNguoiDung(),MucDichOtp.PASSWORD_RESET,TrangThaiOtp.PENDING);
        if(opt.isEmpty())throw new BusinessException(GENERIC_INVALID);
        NhatKyOtp otp=opt.get();
        LocalDateTime now=LocalDateTime.now(ZoneOffset.UTC);
        if(otp.getKenhGui()!=channel||!id.equalsIgnoreCase(otp.getThongTinLienHe()))
            throw new BusinessException(GENERIC_INVALID);
        if(!now.isBefore(otp.getThoiGianHetHan())){
            otp.setTrangThai(TrangThaiOtp.EXPIRED);otps.saveAndFlush(otp);
            throw new BusinessException(GENERIC_INVALID);
        }
        int tries=otp.getSoLanThu()+1;
        otp.setSoLanThu(tries);
        if(!encoder.matches(input.maOtp(),otp.getMaOtpBam())){
            if(tries>=MAX_TRIES)otp.setTrangThai(TrangThaiOtp.CANCELLED);
            otps.saveAndFlush(otp);
            throw new BusinessException(GENERIC_INVALID);
        }
        // Mark all other unused reset codes stale. Password hash and JWT version
        // are written atomically with OTP consumption.
        var pending=otps.findAllByMaNguoiDungAndMucDichAndTrangThai(
                user.getMaNguoiDung(),MucDichOtp.PASSWORD_RESET,TrangThaiOtp.PENDING);
        for(var old:pending){
            old.setTrangThai(old.getMaOtp().equals(otp.getMaOtp())?TrangThaiOtp.VERIFIED:TrangThaiOtp.CANCELLED);
            if(old.getMaOtp().equals(otp.getMaOtp()))old.setThoiGianXacMinh(now);
        }
        otps.saveAll(pending);
        user.setMatKhauMaHoa(encoder.encode(input.matKhauMoi()));
        user.setPhienBanMatKhau(user.getPhienBanMatKhau()+1);
        user.setSoLanDangNhapSai(0);
        user.setKhoaDangNhapDen(null);
        users.saveAndFlush(user);
    }

    private boolean eligible(NguoiDung user,KenhGuiOtp channel,String identifier){
        if(user.getTrangThaiTaiKhoan()!=TrangThaiTaiKhoan.ACTIVE&&
           user.getTrangThaiTaiKhoan()!=TrangThaiTaiKhoan.PENDING_EKYC)return false;
        if(channel==KenhGuiOtp.EMAIL)return user.getEmail()!=null
               &&identifier.equalsIgnoreCase(user.getEmail());
        if(channel!=KenhGuiOtp.SMS||!sms.configured()||!identifier.equals(user.getSoDienThoai()))return false;
        // SMS account recovery requires both APPROVED eKYC and proof of ownership
        // of the CURRENT phone via a real delivered phone-change or registration OTP.
        if(!ekyc.existsByMaNguoiDungAndTrangThai(user.getMaNguoiDung(),TrangThaiEkyc.APPROVED))return false;
        return phoneProof(user.getMaNguoiDung(),identifier,MucDichOtp.PHONE_CHANGE)
            ||phoneProof(user.getMaNguoiDung(),identifier,MucDichOtp.REGISTRATION);
    }
    private boolean phoneProof(Long userId,String id,MucDichOtp purpose){
        return otps.existsByMaNguoiDungAndMucDichAndKenhGuiAndTrangThaiAndThongTinLienHe(
              userId,purpose,KenhGuiOtp.SMS,TrangThaiOtp.VERIFIED,id);
    }
    private Optional<NguoiDung> lookup(String id,KenhGuiOtp channel){
        return channel==KenhGuiOtp.EMAIL?users.findByEmailIgnoreCase(id):users.findBySoDienThoai(id);
    }
    private boolean validIdentifier(String id,KenhGuiOtp channel){
        return channel==KenhGuiOtp.EMAIL
                ? id.matches("(?i)^[^@\\s]{1,80}@[^@\\s]{1,165}$")
                : channel==KenhGuiOtp.SMS&&id.matches("0[0-9]{9}");
    }
    private String normalize(String id){return id==null?"":id.trim().toLowerCase(Locale.ROOT);}
}
