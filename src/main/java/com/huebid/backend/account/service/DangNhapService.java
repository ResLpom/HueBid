package com.huebid.backend.account.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.huebid.backend.account.dto.DangNhapRequest;
import com.huebid.backend.account.dto.DangNhapResponse;
import com.huebid.backend.account.dto.ThongTinTaiKhoanResponse;
import com.huebid.backend.account.entity.NguoiDung;
import com.huebid.backend.account.entity.HoSoNguoiDung;
import com.huebid.backend.account.entity.TrangThaiTaiKhoan;
import com.huebid.backend.account.entity.VaiTro;
import com.huebid.backend.account.entity.TrangThaiEkyc;
import com.huebid.backend.account.entity.VaiTroNguoiDung;
import com.huebid.backend.account.exception.LoginException;
import com.huebid.backend.account.repository.NguoiDungDangNhapRepository;
import com.huebid.backend.account.repository.NguoiDungRepository;
import com.huebid.backend.account.repository.HoSoNguoiDungRepository;
import com.huebid.backend.account.repository.VaiTroNguoiDungRepository;
import com.huebid.backend.account.repository.VaiTroRepository;
import com.huebid.backend.account.repository.XacMinhEkycRepository;
import com.huebid.backend.common.security.JwtProperties;
import com.huebid.backend.common.security.JwtService;

@Service
public class DangNhapService {
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCK_MINUTES = 15;
    private static final Set<String> ALLOWED_ROLES = Set.of("BIDDER", "SELLER", "ADMIN");

    private final NguoiDungDangNhapRepository loginRepository;
    private final NguoiDungRepository nguoiDungRepository;
    private final HoSoNguoiDungRepository hoSoNguoiDungRepository;
    private final VaiTroNguoiDungRepository userRoleRepository;
    private final VaiTroRepository roleRepository;
    private final XacMinhEkycRepository ekycRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;

    public DangNhapService(
            NguoiDungDangNhapRepository loginRepository,
            NguoiDungRepository nguoiDungRepository,
            HoSoNguoiDungRepository hoSoNguoiDungRepository,
            VaiTroNguoiDungRepository userRoleRepository,
            VaiTroRepository roleRepository,
            XacMinhEkycRepository ekycRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtProperties jwtProperties) {
        this.loginRepository = loginRepository;
        this.nguoiDungRepository = nguoiDungRepository;
        this.hoSoNguoiDungRepository = hoSoNguoiDungRepository;
        this.userRoleRepository = userRoleRepository;
        this.roleRepository = roleRepository;
        this.ekycRepository = ekycRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
    }

    // Keep failed-attempt updates even when the request is rejected.
    @Transactional(noRollbackFor = LoginException.class)
    public DangNhapResponse dangNhap(DangNhapRequest request) {
        String identifier = request.emailHoacSoDienThoai().trim();
        // Registration OTP verifies the ACCOUNT (UNVERIFIED -> PENDING_EKYC).
        // The verified account can subsequently sign in with either its email
        // or its registered phone number, using the SAME password hash.
        NguoiDung user = findAccountForLogin(identifier)
                .orElseThrow(() -> new LoginException(HttpStatus.UNAUTHORIZED,
                        "Email/SĐT hoặc mật khẩu không đúng"));

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (user.getTrangThaiTaiKhoan() == TrangThaiTaiKhoan.LOCKED) {
            throw new LoginException(HttpStatus.FORBIDDEN, "Tài khoản đã bị khóa");
        }

        LocalDateTime lockedUntil = user.getKhoaDangNhapDen();
        if (lockedUntil != null && now.isBefore(lockedUntil)) {
            throw new LoginException(HttpStatus.TOO_MANY_REQUESTS,
                    "Đăng nhập đang tạm khóa 15 phút vì nhập sai mật khẩu nhiều lần");
        }
        if (lockedUntil != null) {
            user.setKhoaDangNhapDen(null);
            user.setSoLanDangNhapSai(0);
        }

        if (!passwordEncoder.matches(request.matKhau(), user.getMatKhauMaHoa())) {
            int attempts = (user.getSoLanDangNhapSai() == null
                    ? 0 : user.getSoLanDangNhapSai()) + 1;
            user.setSoLanDangNhapSai(attempts);
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                user.setKhoaDangNhapDen(now.plusMinutes(LOCK_MINUTES));
                nguoiDungRepository.saveAndFlush(user);
                throw new LoginException(HttpStatus.TOO_MANY_REQUESTS,
                        "Đăng nhập đang tạm khóa 15 phút vì nhập sai mật khẩu nhiều lần");
            }
            nguoiDungRepository.saveAndFlush(user);
            throw new LoginException(HttpStatus.UNAUTHORIZED,
                    "Email/SĐT hoặc mật khẩu không đúng");
        }

        if (user.getTrangThaiTaiKhoan() == TrangThaiTaiKhoan.UNVERIFIED) {
            throw new LoginException(HttpStatus.FORBIDDEN,
                    "Tài khoản chưa xác minh OTP đăng ký");
        }
        if (user.getTrangThaiTaiKhoan() != TrangThaiTaiKhoan.PENDING_EKYC
                && user.getTrangThaiTaiKhoan() != TrangThaiTaiKhoan.ACTIVE) {
            throw new LoginException(HttpStatus.FORBIDDEN,
                    "Trạng thái tài khoản không cho phép đăng nhập");
        }

        user.setSoLanDangNhapSai(0);
        user.setKhoaDangNhapDen(null);
        user.setDangNhapGanNhatLuc(now);
        nguoiDungRepository.saveAndFlush(user);

        List<String> roles = layVaiTro(user.getMaNguoiDung(), user.getTrangThaiTaiKhoan());
        String username = user.getEmail() != null ? user.getEmail() : user.getSoDienThoai();
        boolean rememberLogin = request.ghiNhoDangNhap();
        String accessToken = rememberLogin
                ? jwtService.generateRememberedAccessToken(
                        user.getMaNguoiDung(), username, roles, user.getPhienBanMatKhau())
                : jwtService.generateAccessToken(
                        user.getMaNguoiDung(), username, roles, user.getPhienBanMatKhau());

        long expiresIn = rememberLogin
                ? 7L * 24 * 60 * 60
                : jwtProperties.accessTokenMinutes() * 60L;

        return new DangNhapResponse(accessToken, "Bearer",
                expiresIn, user.getMaNguoiDung(),
                user.getTrangThaiTaiKhoan().name(), roles);
    }

    /**
     * Resolve both login identifiers to the same NGUOIDUNG row.
     * For phone numbers, normalize common Vietnamese representations first.
     * The legacy-formatted lookup is used only if the indexed canonical lookup
     * misses. Never choose an arbitrary user if legacy rows are ambiguous.
     */
    private Optional<NguoiDung> findAccountForLogin(String identifier) {
        if (identifier.contains("@")) {
            return loginRepository.findByEmailForLogin(identifier);
        }
        List<String> variants = SoDienThoaiDangNhap.lookupVariants(identifier);
        if (variants.isEmpty()) return Optional.empty();

        Optional<NguoiDung> exact = loginRepository.findByPhoneForLogin(variants.get(0));
        if (exact.isPresent()) return exact;

        List<NguoiDung> legacyMatches = loginRepository.findByPhoneAliasesForLogin(variants);
        return legacyMatches.size() == 1 ? Optional.of(legacyMatches.get(0)) : Optional.empty();
    }

    @Transactional(readOnly = true)
    public ThongTinTaiKhoanResponse thongTinTaiKhoan(Long userId) {
        NguoiDung user = nguoiDungRepository.findById(userId)
                .orElseThrow(() -> new LoginException(HttpStatus.UNAUTHORIZED,
                        "Token không tương ứng tài khoản hiện có"));
        if (user.getTrangThaiTaiKhoan() == TrangThaiTaiKhoan.LOCKED
                || user.getTrangThaiTaiKhoan() == TrangThaiTaiKhoan.UNVERIFIED) {
            throw new LoginException(HttpStatus.UNAUTHORIZED,
                    "Tài khoản không còn được phép truy cập");
        }
        HoSoNguoiDung profile = hoSoNguoiDungRepository.findById(userId).orElse(null);
        return new ThongTinTaiKhoanResponse(user.getMaNguoiDung(),
                user.getEmail(), user.getSoDienThoai(),
                profile == null ? null : profile.getHoTen(),
                profile == null ? null : profile.getDiaChiGiaoHang(),
                profile == null ? null : profile.getTenNganHang(),
                profile == null ? null : profile.getSoTaiKhoanNganHang(),
                profile == null ? null : profile.getTenChuTaiKhoan(),
                user.getTrangThaiTaiKhoan().name(),
                layVaiTro(userId, user.getTrangThaiTaiKhoan()));
    }

    private List<String> layVaiTro(Long userId, TrangThaiTaiKhoan state) {
        List<Short> roleIds = userRoleRepository.findAllByMaNguoiDung(userId)
                .stream().map(VaiTroNguoiDung::getMaVaiTro).distinct().toList();
        if (roleIds.isEmpty()) return List.of();
        Set<String> persisted = new java.util.HashSet<>();
        roleRepository.findAllById(roleIds).stream()
                .filter(role -> Boolean.TRUE.equals(role.getDangHoatDong()))
                .map(VaiTro::getTenVaiTro)
                .filter(ALLOWED_ROLES::contains)
                .forEach(persisted::add);
        if (state != TrangThaiTaiKhoan.ACTIVE) return List.of();
        // ADMIN is a super-role in JWT and UI. This does not change persisted
        // assignments; live database checks still verify ADMIN is active.
        if (persisted.contains("ADMIN")) {
            return List.of("ADMIN", "BIDDER", "SELLER");
        }
        // A manually assigned role does not become usable before eKYC approval.
        if (!ekycRepository.existsByMaNguoiDungAndTrangThai(userId, TrangThaiEkyc.APPROVED)) {
            return List.of();
        }
        return persisted.stream().sorted().toList();
    }
}
