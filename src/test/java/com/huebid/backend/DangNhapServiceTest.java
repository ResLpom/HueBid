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
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.huebid.backend.account.dto.DangNhapRequest;
import com.huebid.backend.account.dto.DangNhapResponse;
import com.huebid.backend.account.entity.NguoiDung;
import com.huebid.backend.account.entity.VaiTro;
import com.huebid.backend.account.entity.VaiTroNguoiDung;
import com.huebid.backend.account.entity.TrangThaiEkyc;
import com.huebid.backend.account.entity.TrangThaiTaiKhoan;
import com.huebid.backend.account.exception.LoginException;
import com.huebid.backend.account.repository.NguoiDungDangNhapRepository;
import com.huebid.backend.account.repository.NguoiDungRepository;
import com.huebid.backend.account.repository.HoSoNguoiDungRepository;
import com.huebid.backend.account.repository.VaiTroNguoiDungRepository;
import com.huebid.backend.account.repository.VaiTroRepository;
import com.huebid.backend.account.repository.XacMinhEkycRepository;
import com.huebid.backend.common.security.JwtProperties;
import com.huebid.backend.common.security.JwtService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DangNhapServiceTest {
    @Mock NguoiDungDangNhapRepository loginRepo;
    @Mock NguoiDungRepository userRepo;
    @Mock HoSoNguoiDungRepository profileRepo;
    @Mock VaiTroNguoiDungRepository userRoleRepo;
    @Mock VaiTroRepository roleRepo;
    @Mock XacMinhEkycRepository ekycRepo;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;

    DangNhapService service;
    NguoiDung user;
    DangNhapRequest request;

    @BeforeEach
    void setup() {
        service = new DangNhapService(loginRepo, userRepo, profileRepo, userRoleRepo,
                roleRepo, ekycRepo, passwordEncoder, jwtService,
                new JwtProperties("abcdefghijklmnopqrstuvwxyz0123456789", 30));
        user = new NguoiDung();
        user.setMaNguoiDung(1L);
        user.setEmail("test@example.com");
        user.setMatKhauMaHoa("stored-hash");
        user.setSoLanDangNhapSai(0);
        user.setTrangThaiTaiKhoan(TrangThaiTaiKhoan.PENDING_EKYC);
        request = new DangNhapRequest("test@example.com", "Test@12345");
    }

    @Test
    void loginSuccessPendingEkyc() {
        when(loginRepo.findByEmailForLogin("test@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(true);
        when(userRoleRepo.findAllByMaNguoiDung(1L)).thenReturn(List.of());
        when(jwtService.generateAccessToken(1L, "test@example.com", List.of(), 0))
                .thenReturn("test-token");

        DangNhapResponse result = service.dangNhap(request);

        assertEquals("test-token", result.accessToken());
        assertEquals("Bearer", result.tokenType());
        assertEquals(1800, result.expiresIn());
        assertEquals("PENDING_EKYC", result.trangThaiTaiKhoan());
        assertTrue(result.vaiTro().isEmpty());
        assertEquals(0, user.getSoLanDangNhapSai());
        assertNotNull(user.getDangNhapGanNhatLuc());
    }


    @Test
    void verifiedByEmailCanAlsoLoginWithRegisteredPhoneAndSamePassword() {
        // PENDING_EKYC confirms the registration email OTP was accepted.
        user.setSoDienThoai("0912345678");
        request = new DangNhapRequest("0912345678", "Test@12345");
        when(loginRepo.findByPhoneForLogin("0912345678")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(true);
        when(userRoleRepo.findAllByMaNguoiDung(1L)).thenReturn(List.of());
        when(jwtService.generateAccessToken(1L, "test@example.com", List.of(), 0))
                .thenReturn("phone-login-token");

        DangNhapResponse result = service.dangNhap(request);

        assertEquals(1L, result.maNguoiDung());
        assertEquals("PENDING_EKYC", result.trangThaiTaiKhoan());
        assertEquals("phone-login-token", result.accessToken());
        verify(passwordEncoder).matches("Test@12345", "stored-hash");
        verify(loginRepo, never()).findByEmailForLogin(any());
    }

    @Test
    void phoneLoginIsRejectedUntilRegistrationOtpHasBeenVerified() {
        user.setSoDienThoai("0912345678");
        user.setTrangThaiTaiKhoan(TrangThaiTaiKhoan.UNVERIFIED);
        request = new DangNhapRequest("0912345678", "Test@12345");
        when(loginRepo.findByPhoneForLogin("0912345678")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(true);

        LoginException error = assertThrows(LoginException.class, () -> service.dangNhap(request));
        assertEquals(HttpStatus.FORBIDDEN, error.getHttpStatus());
        verifyNoInteractions(jwtService);
    }

    @Test
    void failedLoginAttemptsAreSharedByEmailAndPhoneForOneUser() {
        user.setSoDienThoai("0912345678");
        when(loginRepo.findByEmailForLogin("test@example.com")).thenReturn(Optional.of(user));
        when(loginRepo.findByPhoneForLogin("0912345678")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(false);

        assertThrows(LoginException.class, () -> service.dangNhap(request));
        request = new DangNhapRequest("0912345678", "Test@12345");
        assertThrows(LoginException.class, () -> service.dangNhap(request));
        assertEquals(2, user.getSoLanDangNhapSai());
        verify(userRepo, times(2)).saveAndFlush(user);
    }

    @Test
    void countryCodePhoneLoginResolvesToSameAccount() {
        request = new DangNhapRequest("+84 912 345 678", "Test@12345");
        when(loginRepo.findByPhoneForLogin("0912345678")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(true);
        when(userRoleRepo.findAllByMaNguoiDung(1L)).thenReturn(List.of());
        when(jwtService.generateAccessToken(1L, "test@example.com", List.of(), 0))
                .thenReturn("normalized-token");
        assertEquals("normalized-token", service.dangNhap(request).accessToken());
    }

    @Test
    void legacyFormattedPhoneCanBeFoundWithoutChangingStoredAccount() {
        request = new DangNhapRequest("0912345678", "Test@12345");
        when(loginRepo.findByPhoneForLogin("0912345678")).thenReturn(Optional.empty());
        when(loginRepo.findByPhoneAliasesForLogin(List.of(
                "0912345678", "84912345678", "+84912345678")))
                .thenReturn(List.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(true);
        when(userRoleRepo.findAllByMaNguoiDung(1L)).thenReturn(List.of());
        when(jwtService.generateAccessToken(1L, "test@example.com", List.of(), 0))
                .thenReturn("legacy-token");
        assertEquals("legacy-token", service.dangNhap(request).accessToken());
    }

    @Test
    void ambiguousLegacyPhoneCannotLoginToWrongAccount() {
        request = new DangNhapRequest("0912345678", "Test@12345");
        when(loginRepo.findByPhoneForLogin("0912345678")).thenReturn(Optional.empty());
        when(loginRepo.findByPhoneAliasesForLogin(any())).thenReturn(List.of(user, new NguoiDung()));
        LoginException error = assertThrows(LoginException.class, () -> service.dangNhap(request));
        assertEquals(HttpStatus.UNAUTHORIZED, error.getHttpStatus());
        verifyNoInteractions(passwordEncoder, jwtService);
    }

    @Test
    void loginCanIssueSevenDayRememberedToken() {
        request = new DangNhapRequest("test@example.com", "Test@12345", true);
        when(loginRepo.findByEmailForLogin("test@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(true);
        when(userRoleRepo.findAllByMaNguoiDung(1L)).thenReturn(List.of());
        when(jwtService.generateRememberedAccessToken(1L, "test@example.com", List.of(), 0))
                .thenReturn("remembered-token");

        DangNhapResponse result = service.dangNhap(request);

        assertEquals("remembered-token", result.accessToken());
        assertEquals(7L * 24 * 60 * 60, result.expiresIn());
        verify(jwtService).generateRememberedAccessToken(1L, "test@example.com", List.of(), 0);
        verify(jwtService, never()).generateAccessToken(any(), any(), any(), anyInt());
    }

    @Test
    void activeAdminGetsEffectiveRolesForAllModules() {
        user.setTrangThaiTaiKhoan(TrangThaiTaiKhoan.ACTIVE);
        var assigned = new VaiTroNguoiDung(1L, (short) 3, null, null);
        var adminRole = new VaiTro((short) 3, "ADMIN", "Administrator", true);
        when(loginRepo.findByEmailForLogin("test@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(true);
        when(userRoleRepo.findAllByMaNguoiDung(1L)).thenReturn(List.of(assigned));
        when(roleRepo.findAllById(List.of((short)3))).thenReturn(List.of(adminRole));
        when(jwtService.generateAccessToken(1L, "test@example.com", List.of("ADMIN", "BIDDER", "SELLER"), 0))
                .thenReturn("admin-token");

        var response = service.dangNhap(request);
        assertEquals(List.of("ADMIN", "BIDDER", "SELLER"), response.vaiTro());
        verifyNoInteractions(ekycRepo);
    }

    @Test
    void activeSellerWithoutApprovedEkycHasNoBusinessRoles() {
        user.setTrangThaiTaiKhoan(TrangThaiTaiKhoan.ACTIVE);
        var assigned = new VaiTroNguoiDung(1L, (short) 2, null, null);
        var seller = new VaiTro((short) 2, "SELLER", "Seller", true);
        when(loginRepo.findByEmailForLogin("test@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(true);
        when(userRoleRepo.findAllByMaNguoiDung(1L)).thenReturn(List.of(assigned));
        when(roleRepo.findAllById(List.of((short)2))).thenReturn(List.of(seller));
        when(ekycRepo.existsByMaNguoiDungAndTrangThai(1L, TrangThaiEkyc.APPROVED))
                .thenReturn(false);
        when(jwtService.generateAccessToken(1L, "test@example.com", List.of(), 0))
                .thenReturn("restricted-token");

        assertTrue(service.dangNhap(request).vaiTro().isEmpty());
    }

    @Test
    void badPasswordIncrementsAttemptCount() {
        when(loginRepo.findByEmailForLogin("test@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(false);

        LoginException error = assertThrows(LoginException.class, () -> service.dangNhap(request));
        assertEquals(HttpStatus.UNAUTHORIZED, error.getHttpStatus());
        assertEquals(1, user.getSoLanDangNhapSai());
        verify(userRepo).saveAndFlush(user);
        verifyNoInteractions(jwtService);
    }

    @Test
    void fifthBadPasswordLocksForFifteenMinutes() {
        user.setSoLanDangNhapSai(4);
        when(loginRepo.findByEmailForLogin("test@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(false);

        LocalDateTime before = LocalDateTime.now(ZoneOffset.UTC);
        LoginException error = assertThrows(LoginException.class, () -> service.dangNhap(request));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getHttpStatus());
        assertEquals(5, user.getSoLanDangNhapSai());
        assertTrue(user.getKhoaDangNhapDen().isAfter(before.plusMinutes(14)));
        verify(userRepo).saveAndFlush(user);
    }

    @Test
    void tempLockedUserIsRejectedEvenWithCorrectPassword() {
        user.setKhoaDangNhapDen(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(5));
        when(loginRepo.findByEmailForLogin("test@example.com")).thenReturn(Optional.of(user));

        LoginException error = assertThrows(LoginException.class, () -> service.dangNhap(request));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getHttpStatus());
        verifyNoInteractions(jwtService);
    }

    @Test
    void unverifiedAccountCannotGetToken() {
        user.setTrangThaiTaiKhoan(TrangThaiTaiKhoan.UNVERIFIED);
        when(loginRepo.findByEmailForLogin("test@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(true);

        LoginException error = assertThrows(LoginException.class, () -> service.dangNhap(request));
        assertEquals(HttpStatus.FORBIDDEN, error.getHttpStatus());
        verifyNoInteractions(jwtService);
    }

    @Test
    void unknownAccountReturnsGenericUnauthorized() {
        when(loginRepo.findByEmailForLogin("test@example.com")).thenReturn(Optional.empty());
        LoginException error = assertThrows(LoginException.class, () -> service.dangNhap(request));
        assertEquals(HttpStatus.UNAUTHORIZED, error.getHttpStatus());
        verifyNoInteractions(jwtService);
    }

    @Test
    void expiredLockResetsCountersOnSuccessfulLogin() {
        user.setSoLanDangNhapSai(5);
        user.setKhoaDangNhapDen(LocalDateTime.now(ZoneOffset.UTC).minusSeconds(10));
        when(loginRepo.findByEmailForLogin("test@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Test@12345", "stored-hash")).thenReturn(true);
        when(userRoleRepo.findAllByMaNguoiDung(1L)).thenReturn(List.of());
        when(jwtService.generateAccessToken(any(), any(), any(), anyInt())).thenReturn("new-token");

        assertEquals("new-token", service.dangNhap(request).accessToken());
        assertNull(user.getKhoaDangNhapDen());
        assertEquals(0, user.getSoLanDangNhapSai());
    }
}
