package com.huebid.backend.account.admin;

import com.huebid.backend.integrated.common.V2Access;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** ACC-UC07 (SRS V2): verified server-side admin actions, audited and atomic. */
@Service
public class AdminAccountService {
    private final JdbcTemplate jdbc;
    private final V2Access access;
    public AdminAccountService(JdbcTemplate jdbc,V2Access access) {
        this.jdbc=jdbc;this.access=access;
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> search(long adminId,String keyword,String status,String role,int page,int size) {
        access.role(adminId,"ADMIN",false);
        String key=keyword==null?"":keyword.trim();
        String state=status==null?"":status.trim().toUpperCase(java.util.Locale.ROOT);
        String selectedRole=role==null?"":role.trim().toUpperCase(java.util.Locale.ROOT);
        if(key.length()>100 || !(state.isEmpty() || List.of("ACTIVE","UNVERIFIED","PENDING_EKYC","LOCKED").contains(state))
          || !(selectedRole.isEmpty() || List.of("ADMIN","BIDDER","SELLER").contains(selectedRole)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Bộ lọc không hợp lệ.");
        int p=Math.max(0,page),s=Math.max(1,Math.min(size,100));
        String escaped=key.replace("~","~~").replace("%","~%").replace("_","~_").replace("[","~[");
        String like="%"+escaped+"%";
        return jdbc.queryForList("""
            SELECT u.MaNguoiDung, h.HoTen, u.Email, u.SoDienThoai,
                   u.TrangThaiTaiKhoan, u.DangNhapGanNhatLuc,
                   CASE WHEN EXISTS(SELECT 1 FROM dbo.VAITRONGUOIDUNG ur JOIN dbo.VAITRO r ON r.MaVaiTro=ur.MaVaiTro
                                    WHERE ur.MaNguoiDung=u.MaNguoiDung AND r.TenVaiTro='ADMIN') THEN 'ADMIN'
                        WHEN EXISTS(SELECT 1 FROM dbo.VAITRONGUOIDUNG ur JOIN dbo.VAITRO r ON r.MaVaiTro=ur.MaVaiTro
                                    WHERE ur.MaNguoiDung=u.MaNguoiDung AND r.TenVaiTro='SELLER') THEN 'SELLER'
                        WHEN EXISTS(SELECT 1 FROM dbo.VAITRONGUOIDUNG ur JOIN dbo.VAITRO r ON r.MaVaiTro=ur.MaVaiTro
                                    WHERE ur.MaNguoiDung=u.MaNguoiDung AND r.TenVaiTro='BIDDER') THEN 'BIDDER'
                        ELSE 'CHUA_CAP_QUYEN' END AS VaiTroHienThi
            FROM dbo.NGUOIDUNG u LEFT JOIN dbo.HOSONGUOIDUNG h ON h.MaNguoiDung=u.MaNguoiDung
            WHERE (?='' OR u.Email LIKE ? ESCAPE '~' OR u.SoDienThoai LIKE ? ESCAPE '~'
                 OR h.HoTen LIKE ? ESCAPE '~' OR CONVERT(NVARCHAR(30),u.MaNguoiDung) LIKE ? ESCAPE '~')
              AND (?='' OR u.TrangThaiTaiKhoan=?)
              AND (?='' OR EXISTS(SELECT 1 FROM dbo.VAITRONGUOIDUNG ur
                                JOIN dbo.VAITRO r ON r.MaVaiTro=ur.MaVaiTro
                                WHERE ur.MaNguoiDung=u.MaNguoiDung AND r.TenVaiTro=? AND r.DangHoatDong=1))
            ORDER BY u.MaNguoiDung DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,key,like,like,like,like,state,state,selectedRole,selectedRole,(long)p*s,s);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> history(long adminId,long userId) {
        access.role(adminId,"ADMIN",false);
        return jdbc.queryForList("""
            SELECT TOP (50) MaNhatKy, MaNguoiDung, MaAdmin, HanhDong,
                   TrangThaiTruoc, TrangThaiSau, LyDo, TaoLuc
            FROM dbo.NHATKYQUANTRITAIKHOAN WHERE MaNguoiDung=? ORDER BY MaNhatKy DESC
            """,userId);
    }

    static String validateReason(String reason) {
        if(reason==null || reason.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng nhập lý do xử lý tài khoản.");
        String value=reason.trim();
        if(value.length()>500)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Lý do tối đa 500 ký tự.");
        return value;
    }

    @Transactional
    public void change(long adminId,long userId,boolean lock,String rawReason) {
        access.role(adminId,"ADMIN",false);
        if(userId<=0 || userId==adminId)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Không thể khóa/mở khóa chính tài khoản quản trị đang sử dụng.");
        String reason=validateReason(rawReason);
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT TrangThaiTaiKhoan FROM dbo.NGUOIDUNG WITH(UPDLOCK,HOLDLOCK) WHERE MaNguoiDung=?
            """,userId);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy người dùng.");
        Integer targetAdmin=jdbc.queryForObject("""
            SELECT COUNT(*) FROM dbo.VAITRONGUOIDUNG ur JOIN dbo.VAITRO r ON r.MaVaiTro=ur.MaVaiTro
            WHERE ur.MaNguoiDung=? AND r.TenVaiTro='ADMIN' AND r.DangHoatDong=1
            """,Integer.class,userId);
        if(targetAdmin!=null && targetAdmin>0)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Không hỗ trợ khóa tài khoản ADMIN qua màn hình này.");
        String before=String.valueOf(rows.get(0).get("TrangThaiTaiKhoan"));
        String after;
        if(lock) {
            if("LOCKED".equals(before))
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Tài khoản đã bị khóa.");
            after="LOCKED";
        } else {
            if(!"LOCKED".equals(before))
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Tài khoản không ở trạng thái khóa.");
            // Unlock cannot bypass OTP/eKYC. Restore the last pre-lock state;
            // a new approved eKYC may advance PENDING_EKYC to ACTIVE.
            List<String> previous=jdbc.query("""
                SELECT TOP (1) TrangThaiTruoc FROM dbo.NHATKYQUANTRITAIKHOAN
                WHERE MaNguoiDung=? AND HanhDong='LOCK' ORDER BY MaNhatKy DESC
                """,(rs,n)->rs.getString(1),userId);
            if(!previous.isEmpty() && "UNVERIFIED".equals(previous.get(0))) after="UNVERIFIED";
            else {
                Integer approved=jdbc.queryForObject("""
                    SELECT COUNT(*) FROM dbo.XACMINHEKYC WHERE MaNguoiDung=? AND TrangThai='APPROVED'
                    """,Integer.class,userId);
                after=(approved!=null && approved>0)?"ACTIVE":"PENDING_EKYC";
            }
        }
        int affected=jdbc.update("""
            UPDATE dbo.NGUOIDUNG SET TrangThaiTaiKhoan=?,
                PhienBanMatKhau=ISNULL(PhienBanMatKhau,0)+1,
                SoLanDangNhapSai=0,KhoaDangNhapDen=NULL,CapNhatLuc=SYSUTCDATETIME()
            WHERE MaNguoiDung=? AND TrangThaiTaiKhoan=?
            """,after,userId,before);
        if(affected!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Trạng thái vừa thay đổi; vui lòng tải lại.");
        jdbc.update("""
            INSERT INTO dbo.NHATKYQUANTRITAIKHOAN
              (MaNguoiDung,MaAdmin,HanhDong,TrangThaiTruoc,TrangThaiSau,LyDo)
            VALUES(?,?,?,?,?,?)
            """,userId,adminId,lock?"LOCK":"UNLOCK",before,after,reason);
        // Each JWT includes credentialVersion; increasing PhienBanMatKhau immediately
        // invalidates all existing tokens, including remembered 7-day sessions.
    }
}
