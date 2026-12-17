package com.huebid.backend.integrated.sns;

import com.huebid.backend.integrated.common.V2Access;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SnsService {
    private final JdbcTemplate jdbc;
    public SnsService(JdbcTemplate jdbc) {this.jdbc=jdbc;}

    public void notifyUser(long to, String type, String title, String description,
                           String refType, Long refId, String route, String key) {
        if(to<=0) return;
        // SQL idempotency, safe under concurrent events, no externally supplied SQL fragments.
        jdbc.update("""
            INSERT INTO dbo.THONGBAO (MaNguoiDung,LoaiThongBao,TieuDe,NoiDung,DaDoc,
                                      LoaiThamChieu,MaThamChieu,DuongDanLienKet,KhoaChongTrungThongBao)
            SELECT ?,?,?,?,0,?,?,?,?
            WHERE NOT EXISTS(SELECT 1 FROM dbo.THONGBAO WITH(UPDLOCK,HOLDLOCK)
                             WHERE KhoaChongTrungThongBao=?)
            """,to,type,shorten(title,255),description,refType,refId,route,key,key);
    }
    /** Fan out once per ACTIVE BIDDER for a newly published auction. No personal data in payload. */
    public void notifyNewAuction(long sessionId,String assetName) {
        String keyPrefix="AUCTION-NEW-"+sessionId+"-";
        jdbc.update("""
            INSERT INTO dbo.THONGBAO(MaNguoiDung,LoaiThongBao,TieuDe,NoiDung,DaDoc,
                  LoaiThamChieu,MaThamChieu,DuongDanLienKet,KhoaChongTrungThongBao)
            SELECT u.MaNguoiDung,'AUCTION',N'Có phiên đấu giá mới',?,0,
                   'AUCTION',?, ?, CONCAT(?,u.MaNguoiDung)
            FROM dbo.NGUOIDUNG u
            WHERE u.TrangThaiTaiKhoan='ACTIVE'
              AND EXISTS (SELECT 1 FROM dbo.VAITRONGUOIDUNG vr
                          JOIN dbo.VAITRO vrole ON vrole.MaVaiTro=vr.MaVaiTro
                          WHERE vr.MaNguoiDung=u.MaNguoiDung AND vrole.TenVaiTro IN('BIDDER','ADMIN')
                            AND vrole.DangHoatDong=1)
              AND NOT EXISTS (SELECT 1 FROM dbo.THONGBAO n WITH(UPDLOCK,HOLDLOCK)
                              WHERE n.KhoaChongTrungThongBao=CONCAT(?,u.MaNguoiDung))
            """, "Phiên #"+sessionId+": "+shorten(assetName,180),
                sessionId,"#/auctions/"+sessionId,keyPrefix,keyPrefix);
    }

    /** Notify registered bidders when the scheduler opens a session (idempotent). */
    public void notifyAuctionStarted(long sessionId) {
        String prefix="AUCTION-START-"+sessionId+"-";
        jdbc.update("""
            INSERT INTO dbo.THONGBAO(MaNguoiDung,LoaiThongBao,TieuDe,NoiDung,DaDoc,
                  LoaiThamChieu,MaThamChieu,DuongDanLienKet,KhoaChongTrungThongBao)
            SELECT r.MaNguoiDung,'AUCTION',N'Phiên đấu giá đã bắt đầu',
                   N'Phiên #'+CONVERT(NVARCHAR(30),?)+N' đang nhận lượt trả giá.',0,
                   'AUCTION',?, ?, CONCAT(?,r.MaNguoiDung)
            FROM dbo.DANGKYTHAMGIADAUGIA r
            WHERE r.MaPhien=? AND NOT EXISTS(
                SELECT 1 FROM dbo.THONGBAO n WITH(UPDLOCK,HOLDLOCK)
                WHERE n.KhoaChongTrungThongBao=CONCAT(?,r.MaNguoiDung))
            """,sessionId,sessionId,"#/auctions/"+sessionId,prefix,sessionId,prefix);
    }

    /**
     * AUC-UC10: notify every registered bidder when an ADMIN cancels an auction.
     * The key is unique per auction and recipient; retries never duplicate the notice.
     * Called inside AucService.cancel's transaction, along with cancellation and
     * deposit release, so a failed transaction does not leave a misleading notice.
     */
    public void notifyAuctionCanceled(long sessionId) {
        String prefix="AUCTION-CANCEL-"+sessionId+"-";
        jdbc.update("""
            INSERT INTO dbo.THONGBAO(MaNguoiDung,LoaiThongBao,TieuDe,NoiDung,DaDoc,
                  LoaiThamChieu,MaThamChieu,DuongDanLienKet,KhoaChongTrungThongBao)
            SELECT r.MaNguoiDung,'AUCTION',N'Phiên đấu giá đã hủy',
                   N'Phiên #'+CONVERT(NVARCHAR(30),?)+N' đã bị hủy. Khoản cọc được xử lý theo quy định.',0,
                   'AUCTION',?, ?, CONCAT(?,r.MaNguoiDung)
            FROM dbo.DANGKYTHAMGIADAUGIA r
            WHERE r.MaPhien=? AND NOT EXISTS(
                SELECT 1 FROM dbo.THONGBAO n WITH(UPDLOCK,HOLDLOCK)
                WHERE n.KhoaChongTrungThongBao=CONCAT(?,r.MaNguoiDung))
            """,sessionId,sessionId,"#/auctions/"+sessionId,prefix,sessionId,prefix);
    }

    public void notifyOrderDisputeAdmins(long orderId,long disputeId){
        String prefix="DISPUTE-ADMIN-"+disputeId+"-";
        jdbc.update("""
            INSERT INTO dbo.THONGBAO(MaNguoiDung,LoaiThongBao,TieuDe,NoiDung,DaDoc,
                 LoaiThamChieu,MaThamChieu,DuongDanLienKet,KhoaChongTrungThongBao)
            SELECT u.MaNguoiDung,'DISPUTE',N'Có tranh chấp cần xử lý',
                N'Đơn hàng #'+CONVERT(NVARCHAR(30),?)+N' có tranh chấp mới.',0,
                'DISPUTE',?, ?, CONCAT(?,u.MaNguoiDung)
            FROM dbo.NGUOIDUNG u
            WHERE u.TrangThaiTaiKhoan='ACTIVE' AND EXISTS (
              SELECT 1 FROM dbo.VAITRONGUOIDUNG ur JOIN dbo.VAITRO r ON r.MaVaiTro=ur.MaVaiTro
              WHERE ur.MaNguoiDung=u.MaNguoiDung AND r.TenVaiTro='ADMIN' AND r.DangHoatDong=1)
              AND NOT EXISTS(SELECT 1 FROM dbo.THONGBAO n WITH(UPDLOCK,HOLDLOCK)
                  WHERE n.KhoaChongTrungThongBao=CONCAT(?,u.MaNguoiDung))
            """,orderId,disputeId,"#/orders/"+orderId,prefix,prefix);
    }

    private String shorten(String v,int max) {return v.length()<=max?v:v.substring(0,max);}

    @Transactional(readOnly=true)
    public Map<String,Object> inbox(long userId,int page,int size,boolean unreadOnly) {
        int p=Math.max(0,page),s=Math.max(1,Math.min(size,100));
        List<Map<String,Object>> items=jdbc.queryForList("""
            SELECT MaThongBao, LoaiThongBao, TieuDe, NoiDung, DaDoc,
                   LoaiThamChieu, MaThamChieu, DuongDanLienKet, TaoLuc, DocLuc
            FROM dbo.THONGBAO WHERE MaNguoiDung=? AND (?=0 OR DaDoc=0)
            ORDER BY TaoLuc DESC, MaThongBao DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,userId,unreadOnly?1:0,(long)p*s,s);
        Long unread=jdbc.queryForObject("SELECT COUNT_BIG(*) FROM dbo.THONGBAO WHERE MaNguoiDung=? AND DaDoc=0",Long.class,userId);
        return Map.of("content",items,"page",p,"size",s,"unreadCount",unread==null?0L:unread);
    }
    @Transactional
    public void markRead(long userId,long messageId) {
        int changed=jdbc.update("""
            UPDATE dbo.THONGBAO SET DaDoc=1,DocLuc=COALESCE(DocLuc,SYSUTCDATETIME())
            WHERE MaThongBao=? AND MaNguoiDung=?
            """,messageId,userId);
        if(changed!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Notification not found");
    }
    @Transactional
    public int markAllRead(long userId) {
        return jdbc.update("""
            UPDATE dbo.THONGBAO
            SET DaDoc=1, DocLuc=COALESCE(DocLuc,SYSUTCDATETIME())
            WHERE MaNguoiDung=? AND DaDoc=0
            """, userId);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> search(String keyword, Long category, int page, int size) {
        int p=Math.max(page,0), s=Math.max(1,Math.min(size,100));
        String term=keyword==null?"":keyword.trim().replaceAll("\\s+"," ");
        if(term.length()>100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Từ khóa tối đa 100 ký tự.");

        // Build predicates only for supplied filters. SQL Server may fail to infer the
        // datatype of an untyped NULL parameter in patterns such as (? IS NULL OR ...).
        StringBuilder query=new StringBuilder("""
            SELECT t.MaTaiSan,t.TenTaiSan,d.TenDanhMuc,t.TinhTrangTaiSan,y.GiaKhoiDiem
            FROM dbo.TAISANDAUGIA t
            JOIN dbo.YEUCAUDAUGIA y ON y.MaTaiSan=t.MaTaiSan
            JOIN dbo.DANHMUCTAISAN d ON d.MaDanhMuc=t.MaDanhMuc
            WHERE t.CongKhai=1 AND y.TrangThaiYeuCau='APPROVED' AND d.DangHoatDong=1
            """);
        java.util.List<Object> args=new java.util.ArrayList<>();
        if(category!=null) { query.append(" AND d.MaDanhMuc=?"); args.add(category); }
        if(!term.isEmpty()) { query.append(" AND t.TenTaiSan LIKE ? ESCAPE '~'"); args.add(escapeLike(term)); }
        query.append(" ORDER BY t.MaTaiSan DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY");
        args.add((long)p*s); args.add(s);
        return jdbc.queryForList(query.toString(),args.toArray());
    }

    /** SNS-UC01/02: parameterized filters; no untyped NULLs in prepared statements. */
    @Transactional(readOnly=true)
    public List<Map<String,Object>> searchAdvanced(
         String keyword,Long category,java.math.BigDecimal minPrice,java.math.BigDecimal maxPrice,
         String location,String status,java.time.LocalDate startDate,java.time.LocalDate endDate,
         String sort,int page,int size) {
        String term=keyword==null?"":keyword.trim().replaceAll("\\s+"," ");
        String place=location==null?"":location.trim();
        if(term.length()>100 || place.length()>100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Từ khóa/địa điểm tối đa 100 ký tự.");
        if((minPrice!=null && minPrice.signum()<0)||(maxPrice!=null && maxPrice.signum()<0)
          ||(minPrice!=null && maxPrice!=null && minPrice.compareTo(maxPrice)>0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Khoảng giá không hợp lệ.");
        if(startDate!=null && endDate!=null && startDate.isAfter(endDate))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Ngày bắt đầu không được sau ngày kết thúc.");
        String state=status==null?"":status.trim().toUpperCase(java.util.Locale.ROOT);
        if(!state.isEmpty() && !List.of("UPCOMING","ONGOING","PAUSED","ENDED","CANCELED").contains(state))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Trạng thái phiên không hợp lệ.");
        String order=sort==null?"NEWEST":sort.trim().toUpperCase(java.util.Locale.ROOT);
        String orderBy=switch(order) {
            case "NEWEST" -> "t.MaTaiSan DESC";
            case "PRICE_ASC" -> "y.GiaKhoiDiem ASC,t.MaTaiSan DESC";
            case "PRICE_DESC" -> "y.GiaKhoiDiem DESC,t.MaTaiSan DESC";
            case "UPCOMING" -> "CASE WHEN p.TrangThai='UPCOMING' THEN 0 ELSE 1 END, p.ThoiGianBatDau ASC,t.MaTaiSan DESC";
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Cách sắp xếp không hợp lệ.");
        };
        java.time.LocalDateTime fromUtc=startDate==null?null:startDate.atStartOfDay().minusHours(7);
        java.time.LocalDateTime untilUtc=endDate==null?null:endDate.plusDays(1).atStartOfDay().minusHours(7);
        int p=Math.max(0,page), s=Math.max(1,Math.min(100,size));
        StringBuilder query=new StringBuilder("""
            SELECT t.MaTaiSan,t.TenTaiSan,d.TenDanhMuc,t.TinhTrangTaiSan,t.DiaDiemTaiSan,
                   y.GiaKhoiDiem,y.BuocGia,p.MaPhien,p.TrangThai AS TrangThaiPhien,p.ThoiGianBatDau
            FROM dbo.TAISANDAUGIA t
            JOIN dbo.YEUCAUDAUGIA y ON y.MaTaiSan=t.MaTaiSan AND y.TrangThaiYeuCau='APPROVED'
            JOIN dbo.DANHMUCTAISAN d ON d.MaDanhMuc=t.MaDanhMuc AND d.DangHoatDong=1
            OUTER APPLY (SELECT TOP (1) a.MaPhien,a.TrangThai,a.ThoiGianBatDau
                         FROM dbo.PHIENDAUGIA a WHERE a.MaYeuCau=y.MaYeuCau
                         ORDER BY a.MaPhien DESC) p
            WHERE t.CongKhai=1
            """);
        java.util.List<Object> args=new java.util.ArrayList<>();
        if(!term.isEmpty()) { query.append(" AND t.TenTaiSan LIKE ? ESCAPE '~'"); args.add(escapeLike(term)); }
        if(category!=null) { query.append(" AND t.MaDanhMuc=?"); args.add(category); }
        if(minPrice!=null) { query.append(" AND y.GiaKhoiDiem>=?"); args.add(minPrice); }
        if(maxPrice!=null) { query.append(" AND y.GiaKhoiDiem<=?"); args.add(maxPrice); }
        if(!place.isEmpty()) { query.append(" AND t.DiaDiemTaiSan LIKE ? ESCAPE '~'"); args.add(escapeLike(place)); }
        if(!state.isEmpty()) { query.append(" AND p.TrangThai=?"); args.add(state); }
        if(fromUtc!=null) { query.append(" AND p.ThoiGianBatDau>=?"); args.add(fromUtc); }
        if(untilUtc!=null) { query.append(" AND p.ThoiGianBatDau<?"); args.add(untilUtc); }
        query.append(" ORDER BY ").append(orderBy).append(" OFFSET ? ROWS FETCH NEXT ? ROWS ONLY");
        args.add((long)p*s); args.add(s);
        return jdbc.queryForList(query.toString(),args.toArray());
    }
    private static String escapeLike(String value) {
        return "%"+value.replace("~","~~").replace("%","~%").replace("_","~_").replace("[","~[")+"%";
    }

    @Transactional(readOnly=true)
    public Map<String,Object> adminStats() {
        return jdbc.queryForMap("""
            SELECT
              (SELECT COUNT_BIG(*) FROM dbo.NGUOIDUNG) AS userCount,
              (SELECT COUNT_BIG(*) FROM dbo.TAISANDAUGIA) AS productCount,
              (SELECT COUNT_BIG(*) FROM dbo.YEUCAUDAUGIA WHERE TrangThaiYeuCau='PENDING_REVIEW') AS productReviewCount,
              (SELECT COUNT_BIG(*) FROM dbo.PHIENDAUGIA WHERE TrangThai='ONGOING') AS liveAuctionCount,
              (SELECT COUNT_BIG(*) FROM dbo.DONHANG) AS orderCount,
              (SELECT COUNT_BIG(*) FROM dbo.TRANHCHAP WHERE TrangThai NOT IN('RESOLVED','CLOSED')) AS openDisputeCount
            """);
    }
}
