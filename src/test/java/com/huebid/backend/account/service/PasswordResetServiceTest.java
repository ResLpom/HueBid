package com.huebid.backend.account.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.core.env.StandardEnvironment;
import com.huebid.backend.account.dto.PasswordResetSendRequest;
import com.huebid.backend.account.dto.PasswordResetConfirmRequest;
import com.huebid.backend.account.entity.*;
import com.huebid.backend.account.repository.*;
import com.huebid.backend.common.exception.BusinessException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {
    private static StandardEnvironment activeDevEnvironment() {
        StandardEnvironment environment = new StandardEnvironment();
        environment.setActiveProfiles("dev");
        return environment;
    }

    @Mock NguoiDungRepository users;
    @Mock XacMinhEkycRepository ekyc;
    @Mock NhatKyOtpRepository otpLogs;
    @Mock PasswordEncoder encoder;
    @Mock OtpSender sender;
    @Mock TwilioSmsGateway sms;
    private PasswordResetService reset;
    private NguoiDung user;
    private NhatKyOtp otp;

    @BeforeEach void setup() {
        reset = new PasswordResetService(users,ekyc,otpLogs,encoder,sender,sms,
                new PasswordResetThrottle(),"test@example.com",false,"",
                activeDevEnvironment());
        user = new NguoiDung();
        user.setMaNguoiDung(2L);
        user.setEmail("someone@example.com");
        user.setSoDienThoai("0912345678");
        user.setTrangThaiTaiKhoan(TrangThaiTaiKhoan.ACTIVE);
        user.setMatKhauMaHoa("old-hash");
        user.setPhienBanMatKhau(0);
        otp = NhatKyOtp.builder()
                .maNguoiDung(2L).mucDich(MucDichOtp.PASSWORD_RESET)
                .kenhGui(KenhGuiOtp.EMAIL).thongTinLienHe("someone@example.com")
                .maOtpBam("code-hash").soLanThu(0)
                .trangThai(TrangThaiOtp.PENDING)
                .thoiGianHetHan(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(2))
                .taoLuc(LocalDateTime.now(ZoneOffset.UTC)).build();
        otp.setMaOtp(15L);
    }

    @Test void doesNotLeakUnknownAccount() {
        when(users.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());
        String response=reset.request(new PasswordResetSendRequest("missing@example.com",KenhGuiOtp.EMAIL));
        assertTrue(response.contains("Nếu thông tin"));
        verifyNoInteractions(sender);
    }

    @Test void sendEmailOtpStoresOnlyHashAndUsesApprovedContact() {
        when(users.findByEmailIgnoreCase("someone@example.com")).thenReturn(Optional.of(user));
        when(users.findForOtpUpdate(2L)).thenReturn(Optional.of(user));
        when(otpLogs.findFirstByMaNguoiDungAndMucDichOrderByTaoLucDesc(2L,MucDichOtp.PASSWORD_RESET))
                .thenReturn(Optional.empty());
        when(otpLogs.findAllByMaNguoiDungAndMucDichAndTrangThai(
                2L,MucDichOtp.PASSWORD_RESET,TrangThaiOtp.PENDING)).thenReturn(List.of());
        when(encoder.encode(anyString())).thenReturn("hashed-one-time-code");
        reset.request(new PasswordResetSendRequest("someone@example.com",KenhGuiOtp.EMAIL));
        verify(sender).send(eq(KenhGuiOtp.EMAIL),eq("someone@example.com"),matches("[0-9]{6}"));
        verify(otpLogs).saveAndFlush(argThat(row ->
                row.getMucDich()==MucDichOtp.PASSWORD_RESET &&
                "hashed-one-time-code".equals(row.getMaOtpBam()) &&
                row.getTrangThai()==TrangThaiOtp.PENDING));
    }

    @Test void smsRecoveryRequiresVerifiedCurrentPhoneAndApprovedEkyc() {
        when(users.findBySoDienThoai("0912345678")).thenReturn(Optional.of(user));
        when(users.findForOtpUpdate(2L)).thenReturn(Optional.of(user));
        when(sms.configured()).thenReturn(true);
        when(ekyc.existsByMaNguoiDungAndTrangThai(2L,TrangThaiEkyc.APPROVED))
                .thenReturn(false);
        reset.request(new PasswordResetSendRequest("0912345678",KenhGuiOtp.SMS));
        verifyNoInteractions(sender);
    }

    @Test void wrongOtpIncrementsAttemptWithoutChangingPassword() {
        when(users.findByEmailIgnoreCase("someone@example.com")).thenReturn(Optional.of(user));
        when(users.findForOtpUpdate(2L)).thenReturn(Optional.of(user));
        when(otpLogs.findFirstByMaNguoiDungAndMucDichAndTrangThaiOrderByTaoLucDesc(
                2L,MucDichOtp.PASSWORD_RESET,TrangThaiOtp.PENDING)).thenReturn(Optional.of(otp));
        when(encoder.matches("000000","code-hash")).thenReturn(false);
        PasswordResetConfirmRequest body=new PasswordResetConfirmRequest(
                "someone@example.com",KenhGuiOtp.EMAIL,"000000","NewSecure123","NewSecure123");
        assertThrows(BusinessException.class,()->reset.confirm(body));
        assertEquals(1,otp.getSoLanThu());
        verify(users,never()).saveAndFlush(any());
    }

    @Test void validOtpChangesHashAndRevokesExistingJwt() {
        when(users.findByEmailIgnoreCase("someone@example.com")).thenReturn(Optional.of(user));
        when(users.findForOtpUpdate(2L)).thenReturn(Optional.of(user));
        when(otpLogs.findFirstByMaNguoiDungAndMucDichAndTrangThaiOrderByTaoLucDesc(
                2L,MucDichOtp.PASSWORD_RESET,TrangThaiOtp.PENDING)).thenReturn(Optional.of(otp));
        when(encoder.matches("123456","code-hash")).thenReturn(true);
        when(otpLogs.findAllByMaNguoiDungAndMucDichAndTrangThai(
                2L,MucDichOtp.PASSWORD_RESET,TrangThaiOtp.PENDING)).thenReturn(List.of(otp));
        when(encoder.encode("NewSecure123")).thenReturn("new-bcrypt-hash");
        reset.confirm(new PasswordResetConfirmRequest(
                "someone@example.com",KenhGuiOtp.EMAIL,"123456","NewSecure123","NewSecure123"));
        assertEquals(TrangThaiOtp.VERIFIED,otp.getTrangThai());
        assertEquals("new-bcrypt-hash",user.getMatKhauMaHoa());
        assertEquals(1,user.getPhienBanMatKhau());
        verify(users).saveAndFlush(user);
    }
}
