package com.huebid.backend.account.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.huebid.backend.account.dto.DangKyTaiKhoanRequest;
import com.huebid.backend.account.dto.DangKyTaiKhoanResponse;
import com.huebid.backend.account.entity.HoSoNguoiDung;
import com.huebid.backend.account.entity.NguoiDung;
import com.huebid.backend.account.entity.TrangThaiTaiKhoan;
import com.huebid.backend.account.exception.AccountConflictException;
import com.huebid.backend.account.repository.HoSoNguoiDungRepository;
import com.huebid.backend.account.repository.NguoiDungRepository;
import com.huebid.backend.common.exception.BusinessException;

@Service
public class TaiKhoanService {

    private static final String ACC_MSG_09 =
            "SĐT hoặc Email đã tồn tại trên hệ thống.";

    private static final String ACC_MSG_10 =
            "Mật khẩu nhập lại không khớp.";

    private final NguoiDungRepository nguoiDungRepository;
    private final HoSoNguoiDungRepository hoSoNguoiDungRepository;
    private final PasswordEncoder passwordEncoder;

    public TaiKhoanService(
            NguoiDungRepository nguoiDungRepository,
            HoSoNguoiDungRepository hoSoNguoiDungRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.nguoiDungRepository = nguoiDungRepository;
        this.hoSoNguoiDungRepository = hoSoNguoiDungRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public DangKyTaiKhoanResponse dangKy(
            DangKyTaiKhoanRequest request
    ) {

        if (!request.getMatKhau()
                .equals(request.getNhapLaiMatKhau())) {
            throw new BusinessException(ACC_MSG_10);
        }

        String hoTen = request.getHoTen().trim();
        String email = request.getEmail()
                .trim()
                .toLowerCase();
        String soDienThoai = request.getSoDienThoai().trim();

        if (nguoiDungRepository.existsByEmailIgnoreCase(email)
                || nguoiDungRepository.existsBySoDienThoai(soDienThoai)) {
            throw new AccountConflictException(ACC_MSG_09);
        }

        try {
            NguoiDung nguoiDung = new NguoiDung();

            nguoiDung.setTenDangNhap(null);
            nguoiDung.setMatKhauMaHoa(
                    passwordEncoder.encode(request.getMatKhau())
            );
            nguoiDung.setSoDienThoai(soDienThoai);
            nguoiDung.setEmail(email);
            nguoiDung.setTrangThaiTaiKhoan(
                    TrangThaiTaiKhoan.UNVERIFIED
            );
            nguoiDung.setSoLanDangNhapSai(0);

            NguoiDung savedUser =
                    nguoiDungRepository.saveAndFlush(nguoiDung);

            HoSoNguoiDung hoSo =
                    HoSoNguoiDung.builder()
                            .maNguoiDung(savedUser.getMaNguoiDung())
                            .hoTen(hoTen)
                            .build();

            hoSoNguoiDungRepository.saveAndFlush(hoSo);

            return new DangKyTaiKhoanResponse(
                    savedUser.getMaNguoiDung(),
                    savedUser.getEmail(),
                    savedUser.getSoDienThoai(),
                    savedUser.getTrangThaiTaiKhoan().name()
            );

        } catch (DataIntegrityViolationException ex) {
            throw new AccountConflictException(ACC_MSG_09);
        }
    }
}
