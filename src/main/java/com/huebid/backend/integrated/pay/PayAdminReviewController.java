package com.huebid.backend.integrated.pay;

import com.huebid.backend.common.api.ApiResponse;
import com.huebid.backend.integrated.common.V2Access;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** PAY-UC07: read-only administration of real wallet/ledger/hold records. */
@RestController
@RequestMapping("/api/v1/admin/finance")
@PreAuthorize("hasRole('ADMIN')")
public class PayAdminReviewController {
    private final V2Access access;
    private final JdbcTemplate jdbc;
    public PayAdminReviewController(V2Access access,JdbcTemplate jdbc){this.access=access;this.jdbc=jdbc;}
    private void check(Jwt jwt){access.role(access.user(jwt),"ADMIN",false);}
    private static String like(String keyword){
        String key=keyword==null?"":keyword.trim();
        if(key.length()>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Từ khóa tối đa 100 ký tự.");
        return "%"+key.replace("~","~~").replace("%","~%").replace("_","~_").replace("[","~[")+"%";
    }
    private static int size(int n){return Math.max(1,Math.min(100,n));}
    private static int page(int n){return Math.max(0,n);}

    @GetMapping("/wallets")
    public ApiResponse<List<Map<String,Object>>> wallets(@AuthenticationPrincipal Jwt jwt,
        @RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="30") int size){
        check(jwt);String pattern=like(q);
        return ApiResponse.success(jdbc.queryForList("""
            SELECT v.MaVi,v.MaNguoiDung,u.Email,u.SoDienThoai,h.HoTen,v.SoDuKhaDung,v.SoDuBiKhoa,v.TrangThai,v.NgayCapNhat
            FROM dbo.VIDIENTU v JOIN dbo.NGUOIDUNG u ON u.MaNguoiDung=v.MaNguoiDung
            LEFT JOIN dbo.HOSONGUOIDUNG h ON h.MaNguoiDung=u.MaNguoiDung
            WHERE (?='' OR u.Email LIKE ? ESCAPE '~' OR u.SoDienThoai LIKE ? ESCAPE '~'
                   OR h.HoTen LIKE ? ESCAPE '~' OR CONVERT(NVARCHAR(30),v.MaVi) LIKE ? ESCAPE '~')
            ORDER BY v.MaVi DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,q==null?"":q.trim(),pattern,pattern,pattern,pattern,(long)page(page)*size(size),size(size)));
    }
    @GetMapping("/transactions")
    public ApiResponse<List<Map<String,Object>>> transactions(@AuthenticationPrincipal Jwt jwt,
        @RequestParam(defaultValue="") String q,@RequestParam(defaultValue="") String status,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){
        check(jwt);String pattern=like(q);String state=status==null?"":status.trim().toUpperCase(java.util.Locale.ROOT);
        if(state.length()>30 || !state.matches("[A-Z_]*"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Trạng thái không hợp lệ.");
        return ApiResponse.success(jdbc.queryForList("""
            SELECT t.MaGiaoDichThanhToan,t.MaVi,t.MaDonHang,t.MaKhoanKhoa,
                   t.SoTien,t.LoaiGiaoDich,t.TrangThai,t.PhuongThucTT,
                   t.MaGiaoDichCong,t.GhiChu,t.NgayTao,t.NgayCapNhat
            FROM dbo.GIAODICHTHANHTOAN t
            WHERE (?='' OR CONVERT(NVARCHAR(30),t.MaGiaoDichThanhToan) LIKE ? ESCAPE '~'
                     OR t.MaGiaoDichCong LIKE ? ESCAPE '~'
                     OR CONVERT(NVARCHAR(30),t.MaVi) LIKE ? ESCAPE '~')
              AND (?='' OR t.TrangThai=?)
            ORDER BY t.MaGiaoDichThanhToan DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,q==null?"":q.trim(),pattern,pattern,pattern,state,state,(long)page(page)*size(size),size(size)));
    }
    @GetMapping("/holds")
    public ApiResponse<List<Map<String,Object>>> holds(@AuthenticationPrincipal Jwt jwt,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){
        check(jwt);
        return ApiResponse.success(jdbc.queryForList("""
            SELECT k.MaKhoanKhoa,k.MaVi,v.MaNguoiDung,k.MaPhien,k.SoTienDatCoc,
                   k.TrangThai,k.NgayTao,k.NgayGiaiPhong
            FROM dbo.KHOANKHOATIENCOC k JOIN dbo.VIDIENTU v ON v.MaVi=k.MaVi
            ORDER BY k.MaKhoanKhoa DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,(long)page(page)*size(size),size(size)));
    }
    @GetMapping("/ledger")
    public ApiResponse<List<Map<String,Object>>> ledger(@AuthenticationPrincipal Jwt jwt,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){
        check(jwt);
        return ApiResponse.success(jdbc.queryForList("""
            SELECT s.MaSoGiaoDich,s.MaVi,s.MaGiaoDichThanhToan,s.MaKhoanKhoa,s.MaDonHang,
                   s.LoaiGiaoDich,s.SoTien,s.SoDuKhaDungTruoc,s.SoDuKhaDungSau,
                   s.SoDuKhoaTruoc,s.SoDuKhoaSau,s.NgayTao
            FROM dbo.SOGIAODICHVI s ORDER BY s.MaSoGiaoDich DESC
            OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,(long)page(page)*size(size),size(size)));
    }
}
