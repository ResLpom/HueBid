package com.huebid.backend.integrated.auc;

import com.huebid.backend.integrated.common.V2Access;
import com.huebid.backend.integrated.common.V2Keys;
import com.huebid.backend.integrated.common.V2Money;
import com.huebid.backend.integrated.ord.OrdService;
import com.huebid.backend.integrated.pay.PayService;
import com.huebid.backend.integrated.sns.SnsService;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AucService {
    private final JdbcTemplate jdbc;private final V2Access access;private final PayService pay;
    private final OrdService orders;private final SnsService sns;private final AucEventHub hub;
    public AucService(JdbcTemplate jdbc,V2Access access,PayService pay,
                      OrdService orders,SnsService sns,AucEventHub hub){
        this.jdbc=jdbc;this.access=access;this.pay=pay;this.orders=orders;this.sns=sns;this.hub=hub;
    }
    private static LocalDateTime now(){return LocalDateTime.now(ZoneOffset.UTC);}
    private static long id(Map<String,Object> r,String key){return ((Number)r.get(key)).longValue();}
    private static BigDecimal amount(Map<String,Object> r,String key){return (BigDecimal)r.get(key);}
    private static LocalDateTime date(Map<String,Object> r,String key){
        Object value=r.get(key);
        if(value instanceof Timestamp ts)return ts.toLocalDateTime();
        if(value instanceof LocalDateTime dt)return dt;
        throw new IllegalArgumentException("Unexpected SQL Server datetime2 for "+key);
    }
    private static LocalDateTime serverNow(Map<String,Object> row){return date(row,"ServerNow");}
    private LocalDateTime databaseNow(){
        Timestamp value=jdbc.queryForObject("SELECT SYSUTCDATETIME()",Timestamp.class);
        if(value==null)throw new IllegalStateException("SQL Server UTC clock unavailable");
        return value.toLocalDateTime();
    }
    private LocalDateTime persistedBidTime(long bidId){
        Timestamp value=jdbc.queryForObject("SELECT ThoiGianDat FROM dbo.LUOTDATGIA WHERE MaLuotGia=?",Timestamp.class,bidId);
        if(value==null)throw new IllegalStateException("Bid timestamp was not persisted");
        return value.toLocalDateTime();
    }
    private Map<String,Object> locked(long sessionId){
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT *, SYSUTCDATETIME() AS ServerNow
            FROM dbo.PHIENDAUGIA WITH(UPDLOCK,HOLDLOCK) WHERE MaPhien=?
            """,sessionId);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Auction not found");
        return rows.get(0);
    }
    @Transactional(readOnly=true)
    public List<Map<String,Object>> list(int page,int size){
        int p=Math.max(0,page),s=Math.max(1,Math.min(100,size));
        return jdbc.queryForList("""
            SELECT p.MaPhien,p.MaYeuCau,t.MaTaiSan,t.TenTaiSan,
                   d.TenDanhMuc,
                   (SELECT TOP (1) f.MaTepTaiSan
                    FROM dbo.TEPTAISAN f
                    WHERE f.MaTaiSan=t.MaTaiSan
                      AND f.CongKhai=1
                      AND f.LoaiTep='IMAGE'
                    ORDER BY f.ThuTuHienThi, f.MaTepTaiSan) AS MaTepDaiDien,
                   p.ThoiGianBatDau,p.ThoiGianKetThucHienTai,
                   p.GiaKhoiDiem,p.GiaHienTai,p.BuocGia,
                   p.TienCocApDung,p.TrangThai,p.SoLanGiaHan
            FROM dbo.PHIENDAUGIA p
            JOIN dbo.YEUCAUDAUGIA y ON y.MaYeuCau=p.MaYeuCau
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
            LEFT JOIN dbo.DANHMUCTAISAN d ON d.MaDanhMuc=t.MaDanhMuc
            WHERE y.TrangThaiYeuCau='APPROVED' AND t.CongKhai=1
                AND p.TrangThai<>'CANCELED'
            ORDER BY p.MaPhien DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,(long)p*s,s);
    }
    @Transactional(readOnly=true)
    public Map<String,Object> detail(long sessionId){
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT p.MaPhien,p.MaYeuCau,t.MaTaiSan,t.TenTaiSan,t.MoTa,
                p.ThoiGianBatDau,p.ThoiGianKetThucHienTai,SYSUTCDATETIME() AS ServerNow,
                p.GiaKhoiDiem,p.GiaHienTai,p.BuocGia,
                p.TienCocApDung,p.TrangThai,p.SoLanGiaHan,
                p.TamDungLuc,p.ThoiGianConLaiMs,
                CASE WHEN p.MaNguoiThang IS NULL THEN CAST(0 AS BIT) ELSE CAST(1 AS BIT) END AS CoNguoiThang,p.LyDoKetThuc,
                (SELECT COUNT_BIG(*) FROM dbo.LUOTDATGIA l WHERE l.MaPhien=p.MaPhien
                    AND l.TrangThai='VALID') AS SoLuotGia
            FROM dbo.PHIENDAUGIA p
            JOIN dbo.YEUCAUDAUGIA y ON y.MaYeuCau=p.MaYeuCau
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
            WHERE p.MaPhien=? AND y.TrangThaiYeuCau='APPROVED' AND t.CongKhai=1
            """,sessionId);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Auction not public");
        return rows.get(0);
    }
    /** AUC-UC07..12: ADMIN may inspect every session, including canceled ones. */
    @Transactional(readOnly=true)
    public List<Map<String,Object>> adminSessions(long adminId,int page,int size){
        access.role(adminId,"ADMIN",false);
        int p=Math.max(0,page),s=Math.max(1,Math.min(100,size));
        return jdbc.queryForList("""
            SELECT p.MaPhien,t.TenTaiSan,t.MaTaiSan,p.MaYeuCau,p.TrangThai,
                   p.GiaKhoiDiem,p.GiaHienTai,p.BuocGia,p.ThoiGianBatDau,
                   p.ThoiGianKetThucHienTai,p.SoLanGiaHan,p.TamDungLuc,
                   p.ThoiGianConLaiMs,p.LyDoTamDung,p.LyDoHuy,p.LyDoKetThuc,p.MaNguoiThang,
                   p.KetThucLuc,CASE WHEN p.MaNguoiThang IS NULL THEN CAST(0 AS BIT)
                   ELSE CAST(1 AS BIT) END AS CoNguoiThang,
                   (SELECT COUNT_BIG(*) FROM dbo.LUOTDATGIA b WHERE b.MaPhien=p.MaPhien
                       AND b.TrangThai='VALID') AS SoLuotGia,
                   SYSUTCDATETIME() AS ServerNow
            FROM dbo.PHIENDAUGIA p
            JOIN dbo.YEUCAUDAUGIA y ON y.MaYeuCau=p.MaYeuCau
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
            ORDER BY CASE p.TrangThai WHEN 'ONGOING' THEN 0 WHEN 'PAUSED' THEN 1
                       WHEN 'UPCOMING' THEN 2 ELSE 3 END,p.MaPhien DESC
            OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,(long)p*s,s);
    }
    @Transactional(readOnly=true)
    public List<Map<String,Object>> adminHistory(long adminId,long sessionId){
        access.role(adminId,"ADMIN",false);
        return jdbc.queryForList("""
            SELECT TOP (100) MaNhatKy,MaPhien,MaNguoiThucHien,HanhDong,
                   TrangThaiTruoc,TrangThaiSau,LyDo,ThoiGianConLaiMs,TaoLuc
            FROM dbo.NHATKYPHIENDAUGIA WHERE MaPhien=? ORDER BY MaNhatKy DESC
            """,sessionId);
    }
    /** Private answer for the signed-in bidder; does not reveal another bidder's identity. */
    @Transactional(readOnly=true)
    public Map<String,Object> myBidStatus(long userId,long sessionId){
        detail(sessionId);
        var row=jdbc.queryForMap("""
            SELECT p.MaNguoiThang,
               (SELECT COUNT_BIG(*) FROM dbo.LUOTDATGIA l
                WHERE l.MaPhien=p.MaPhien AND l.MaNguoiDung=? AND l.TrangThai='VALID') AS SoLuotGiaCuaToi
            FROM dbo.PHIENDAUGIA p WHERE p.MaPhien=?
            """,userId,sessionId);
        long count=((Number)row.get("SoLuotGiaCuaToi")).longValue();
        boolean leading=row.get("MaNguoiThang")!=null
            && ((Number)row.get("MaNguoiThang")).longValue()==userId;
        return Map.of("daDatGia",count>0,"dangDanDau",leading,"soLuotGiaCuaToi",count);
    }
    /** Audit and state change must commit atomically. */
    private void recordAuctionAudit(long sid,Long actor,String action,String before,
                                    String after,String reason,Long remainingMs){
        jdbc.update("""
            INSERT INTO dbo.NHATKYPHIENDAUGIA
              (MaPhien,MaNguoiThucHien,HanhDong,TrangThaiTruoc,TrangThaiSau,LyDo,ThoiGianConLaiMs)
            VALUES(?,?,?,?,?,?,?)
            """,sid,actor,action,before,after,reason,remainingMs);
    }
    static String requireReason(String reason){
        if(reason==null||reason.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Bắt buộc nhập lý do tạm dừng hoặc hủy phiên.");
        String safe=reason.trim();
        if(safe.length()>500)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Lý do không được quá 500 ký tự.");
        return safe;
    }
    /** Yêu cầu được duyệt, đã công khai và chưa có phiên: dùng cùng điều kiện với create(). */
    @Transactional(readOnly=true)
    public List<Map<String,Object>> eligibleRequests(long adminId){
        access.role(adminId,"ADMIN",false);
        return jdbc.queryForList("""
            ;WITH CategoryTree AS
            (
                SELECT MaDanhMuc, MaTienTo
                FROM dbo.DANHMUCTAISAN
                WHERE MaDanhMucCha IS NULL

                UNION ALL

                SELECT child.MaDanhMuc, parent.MaTienTo
                FROM dbo.DANHMUCTAISAN child
                JOIN CategoryTree parent ON child.MaDanhMucCha=parent.MaDanhMuc
            )
            SELECT y.MaYeuCau, t.MaTaiSan, t.MaTaiSanHienThi, t.TenTaiSan,
                   d.TenDanhMuc, categoryTree.MaTienTo AS MaTienToGoc,
                   y.GiaKhoiDiem
            FROM dbo.YEUCAUDAUGIA y
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
            JOIN dbo.DANHMUCTAISAN d ON d.MaDanhMuc=t.MaDanhMuc
            LEFT JOIN CategoryTree categoryTree ON categoryTree.MaDanhMuc=t.MaDanhMuc
            WHERE y.TrangThaiYeuCau='APPROVED' AND t.CongKhai=1
              AND NOT EXISTS (
                  SELECT 1 FROM dbo.PHIENDAUGIA p WHERE p.MaYeuCau=y.MaYeuCau
              )
            ORDER BY y.PheDuyetLuc DESC, y.MaYeuCau DESC
            OPTION (MAXRECURSION 100)
            """);
    }
    @Transactional
    public Map<String,Object> create(long adminId,long requestId,LocalDateTime start,LocalDateTime end){
        access.role(adminId,"ADMIN",false);
        if(start==null||end==null||!end.isAfter(start)||!start.isAfter(now()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Start must be future and end after start (UTC)");
        var rows=jdbc.queryForList("""
            SELECT y.MaYeuCau,y.GiaKhoiDiem,y.GiaDuTru,y.BuocGia,y.TienCocDeXuat,t.TenTaiSan
            FROM dbo.YEUCAUDAUGIA y JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
            WHERE y.MaYeuCau=? AND y.TrangThaiYeuCau='APPROVED' AND t.CongKhai=1
                AND NOT EXISTS(SELECT 1 FROM dbo.PHIENDAUGIA p WHERE p.MaYeuCau=y.MaYeuCau)
            """,requestId);
        if(rows.size()!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Request not approved or session already exists");
        Map<String,Object> r=rows.get(0);
        BigDecimal min=V2Money.positive(amount(r,"GiaKhoiDiem"));
        BigDecimal step=V2Money.positive(amount(r,"BuocGia"));
        BigDecimal deposit=V2Money.positive(amount(r,"TienCocDeXuat"));
        BigDecimal reserve=r.get("GiaDuTru")==null?null:V2Money.positive(amount(r,"GiaDuTru"));
        long result=V2Keys.insert(jdbc,"""
            INSERT INTO dbo.PHIENDAUGIA(MaYeuCau,ThoiGianBatDau,ThoiGianKetThuc,
                 ThoiGianKetThucHienTai,GiaKhoiDiem,GiaDuTru,BuocGia,TienCocApDung,GiaHienTai,TrangThai)
            VALUES(?,?,?,?,?,?,?,?,?,'UPCOMING')
            """,ps->{V2Keys.parameter(ps,1,requestId);V2Keys.parameter(ps,2,Timestamp.valueOf(start));
                V2Keys.parameter(ps,3,Timestamp.valueOf(end));V2Keys.parameter(ps,4,Timestamp.valueOf(end));
                V2Keys.parameter(ps,5,min);
                if(reserve==null){try{ps.setNull(6,java.sql.Types.DECIMAL);}catch(java.sql.SQLException e){throw new IllegalStateException(e);}}
                else V2Keys.parameter(ps,6,reserve);
                V2Keys.parameter(ps,7,step);
                V2Keys.parameter(ps,8,deposit);V2Keys.parameter(ps,9,min);});
        sns.notifyNewAuction(result, String.valueOf(r.get("TenTaiSan")));
        return Map.of("maPhien",result,"trangThai","UPCOMING");
    }
    /** AUC-UC04: SYSTEM automatically opens every due UPCOMING session. */
    @Transactional
    public int openDueSessions(){
        List<Long> due=jdbc.queryForList("""
            SELECT TOP (50) MaPhien
            FROM dbo.PHIENDAUGIA WITH(UPDLOCK,READPAST,ROWLOCK)
            WHERE TrangThai='UPCOMING'
              AND ThoiGianBatDau<=SYSUTCDATETIME()
              AND ThoiGianKetThucHienTai>SYSUTCDATETIME()
            ORDER BY ThoiGianBatDau,MaPhien
            """,Long.class);
        int opened=0;
        for(Long sessionId:due){
            int changed=jdbc.update("""
                UPDATE dbo.PHIENDAUGIA
                SET TrangThai='ONGOING',MoLuc=COALESCE(MoLuc,SYSUTCDATETIME()),
                    CapNhatLuc=SYSUTCDATETIME()
                WHERE MaPhien=? AND TrangThai='UPCOMING'
                  AND ThoiGianBatDau<=SYSUTCDATETIME()
                  AND ThoiGianKetThucHienTai>SYSUTCDATETIME()
                """,sessionId);
            if(changed==1){
                opened++;
                sns.notifyAuctionStarted(sessionId);
                hub.afterCommit(sessionId,"STATE",Map.of("status","ONGOING"));
            }
        }
        return opened;
    }

    @Transactional
    public void start(long adminId,long sessionId){
        access.role(adminId,"ADMIN",false);var r=locked(sessionId);
        LocalDateTime current=serverNow(r);
        if(!"UPCOMING".equals(r.get("TrangThai")) || current.isBefore(date(r,"ThoiGianBatDau")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên chưa đến thời điểm mở.");
        if(!current.isBefore(date(r,"ThoiGianKetThucHienTai")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Thời gian phiên đã kết thúc; hệ thống sẽ chốt phiên không có lượt giá.");
        jdbc.update("UPDATE dbo.PHIENDAUGIA SET TrangThai='ONGOING',MoLuc=COALESCE(MoLuc,SYSUTCDATETIME()),CapNhatLuc=SYSUTCDATETIME() WHERE MaPhien=?",sessionId);
        sns.notifyAuctionStarted(sessionId);
        hub.afterCommit(sessionId,"STATE",Map.of("status","ONGOING"));
    }
    /** AUC-UC09: freeze the UTC countdown and require a PauseReason. */
    @Transactional
    public void pauseResume(long adminId,long sessionId,boolean pause,String reason){
        access.role(adminId,"ADMIN",false);
        var row=locked(sessionId);
        String before=pause?"ONGOING":"PAUSED";
        if(!before.equals(row.get("TrangThai")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                pause?"Chỉ phiên đang diễn ra mới được tạm dừng.":"Chỉ phiên đang tạm dừng mới được tiếp tục.");
        if(pause){
            String explanation=requireReason(reason);
            long remaining=Duration.between(serverNow(row),date(row,"ThoiGianKetThucHienTai")).toMillis();
            if(remaining<=0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên đã hết thời gian, không thể tạm dừng.");
            jdbc.update("""
                UPDATE dbo.PHIENDAUGIA
                SET TrangThai='PAUSED',TamDungLuc=SYSUTCDATETIME(),ThoiGianConLaiMs=?,
                    LyDoTamDung=?,CapNhatLuc=SYSUTCDATETIME() WHERE MaPhien=?
                """,remaining,explanation,sessionId);
            recordAuctionAudit(sessionId,adminId,"PAUSE","ONGOING","PAUSED",explanation,remaining);
            hub.afterCommit(sessionId,"STATE",Map.of("status","PAUSED","remainingMs",remaining));
        }else{
            Object saved=row.get("ThoiGianConLaiMs");
            if(saved==null&&row.get("TamDungLuc")==null)
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Phiên tạm dừng cũ thiếu thời điểm dừng; cần ADMIN kiểm tra dữ liệu trước khi tiếp tục.");
            long remaining=saved instanceof Number n?n.longValue():
                Duration.between(date(row,"TamDungLuc"),date(row,"ThoiGianKetThucHienTai")).toMillis();
            if(remaining<=0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Thời gian còn lại không hợp lệ.");
            LocalDateTime newEnd=serverNow(row).plusNanos(remaining*1_000_000L);
            jdbc.update("""
                UPDATE dbo.PHIENDAUGIA SET TrangThai='ONGOING',
                    ThoiGianKetThucHienTai=?,TamDungLuc=NULL,ThoiGianConLaiMs=NULL,
                    CapNhatLuc=SYSUTCDATETIME() WHERE MaPhien=?
                """,Timestamp.valueOf(newEnd),sessionId);
            recordAuctionAudit(sessionId,adminId,"RESUME","PAUSED","ONGOING",null,remaining);
            hub.afterCommit(sessionId,"STATE",Map.of("status","ONGOING",
                    "deadline",newEnd.toString()));
        }
    }
    /** AUC-UC10: only UPCOMING/ONGOING in original SRS V2 (PAUSED is TBD). */
    @Transactional
    public void cancel(long adminId,long sessionId,String reason){
        access.role(adminId,"ADMIN",false);
        String explanation=requireReason(reason);
        var row=locked(sessionId);
        String before=String.valueOf(row.get("TrangThai"));
        if(!"UPCOMING".equals(before)&&!"ONGOING".equals(before))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "SRS V2 chỉ cho hủy phiên sắp diễn ra/đang diễn ra. Hủy PAUSED cần nhóm chốt trong V3.");
        if(!serverNow(row).isBefore(date(row,"ThoiGianKetThucHienTai")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Phiên đã hết thời gian; chờ hệ thống xác định kết quả thay vì hủy.");
        // Archive all recorded bids in LUOTDATGIA: never delete bidding history on cancel.
        jdbc.update("""
            UPDATE dbo.PHIENDAUGIA SET TrangThai='CANCELED',KetThucLuc=SYSUTCDATETIME(),
                LyDoKetThuc='ADMIN_CANCELED',LyDoHuy=?,MaNguoiThang=NULL,
                TamDungLuc=NULL,ThoiGianConLaiMs=NULL,CapNhatLuc=SYSUTCDATETIME()
            WHERE MaPhien=?
            """,explanation,sessionId);
        recordAuctionAudit(sessionId,adminId,"CANCEL",before,"CANCELED",explanation,null);
        // PAY owns the deposit release and WALLET_LEDGER; remains in this transaction.
        pay.releaseUnwonDeposits(sessionId,null);
        sns.notifyAuctionCanceled(sessionId);
        hub.afterCommit(sessionId,"STATE",Map.of("status","CANCELED"));
    }
    @Transactional
    public Map<String,Object> register(long userId,long sessionId){
        access.role(userId,"BIDDER",true);
        var session=locked(sessionId);
        String status=String.valueOf(session.get("TrangThai"));
        if(!status.equals("UPCOMING")&&!status.equals("ONGOING"))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên không còn nhận đăng ký tham gia.");
        if(!serverNow(session).isBefore(date(session,"ThoiGianKetThucHienTai")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên đã kết thúc, không thể đăng ký.");
        Long owner=jdbc.queryForObject("""
            SELECT t.MaNguoiDung FROM dbo.PHIENDAUGIA p
            JOIN dbo.YEUCAUDAUGIA y ON y.MaYeuCau=p.MaYeuCau
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan WHERE p.MaPhien=?
            """,Long.class,sessionId);
        if(owner!=null&&owner==userId)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Chủ sở hữu không được đăng ký hoặc đặt giá tài sản của chính mình.");
        var existing=jdbc.queryForList("""
            SELECT MaKhoanKhoa,TrangThaiDieuKien FROM dbo.DANGKYTHAMGIADAUGIA
            WHERE MaPhien=? AND MaNguoiDung=?
            """,sessionId,userId);
        if(!existing.isEmpty()){
            if(!"ELIGIBLE".equals(existing.get(0).get("TrangThaiDieuKien")))
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Đăng ký đã tồn tại nhưng chưa đủ điều kiện hoặc khoản cọc chưa hợp lệ.");
            return Map.of("maPhien",sessionId,"maKhoanKhoa",id(existing.get(0),"MaKhoanKhoa"),"trangThaiDieuKien","ELIGIBLE");
        }
        long holdId=pay.hold(userId,sessionId,amount(session,"TienCocApDung"));
        jdbc.update("""
            INSERT INTO dbo.DANGKYTHAMGIADAUGIA(MaPhien,MaNguoiDung,MaKhoanKhoa,TrangThaiDieuKien,DuDieuKienLuc)
            VALUES(?,?,?,'ELIGIBLE',SYSUTCDATETIME())
            """,sessionId,userId,holdId);
        return Map.of("maPhien",sessionId,"maKhoanKhoa",holdId,"trangThaiDieuKien","ELIGIBLE");
    }
    private void ensureBidEligible(long sessionId,long userId){
        Long registered=jdbc.queryForObject("""
            SELECT COUNT_BIG(*) FROM dbo.DANGKYTHAMGIADAUGIA g
            JOIN dbo.KHOANKHOATIENCOC h ON h.MaKhoanKhoa=g.MaKhoanKhoa
            WHERE g.MaPhien=? AND g.MaNguoiDung=? AND g.TrangThaiDieuKien='ELIGIBLE'
               AND h.TrangThai='ACTIVE' AND h.MaPhien=?
            """,Long.class,sessionId,userId,sessionId);
        if(registered==null||registered==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Bạn cần đăng ký phiên và có khoản tiền cọc đang ACTIVE mới được đặt giá.");
    }
    @Transactional
    public Map<String,Object> manualBid(long userId,long sessionId,BigDecimal proposed,String key){
        access.role(userId,"BIDDER",true);
        BigDecimal price=V2Money.positive(proposed);
        if(key==null||!key.matches("[A-Za-z0-9._:-]{8,100}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid Idempotency-Key");

        Map<String,Object> auction=locked(sessionId);
        List<Map<String,Object>> old=jdbc.queryForList(
                "SELECT MaLuotGia,MaPhien,MaNguoiDung,GiaDat FROM dbo.LUOTDATGIA WHERE KhoaIdempotency=?",key);
        if(!old.isEmpty()){
            Map<String,Object> first=old.get(0);
            if(id(first,"MaPhien")!=sessionId || id(first,"MaNguoiDung")!=userId
                    || amount(first,"GiaDat").compareTo(price)!=0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Idempotency conflict");
            return Map.of("maLuotGia",id(first,"MaLuotGia"),"giaDat",price,"replayed",true);
        }

        LocalDateTime currentTime=serverNow(auction);
        String status=String.valueOf(auction.get("TrangThai"));
        if("UPCOMING".equals(status))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên chưa bắt đầu; chưa được phép đặt giá.");
        if("PAUSED".equals(status))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên đang tạm dừng; chức năng đặt giá bị khóa.");
        if("CANCELED".equals(status))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên đã bị hủy.");
        if("ENDED".equals(status)||!currentTime.isBefore(date(auction,"ThoiGianKetThucHienTai")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên đã kết thúc; không tiếp nhận lượt đặt giá mới.");
        if(!"ONGOING".equals(status))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên hiện không nhận đặt giá.");
        if(currentTime.isBefore(date(auction,"ThoiGianBatDau")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên chưa bắt đầu; chưa được phép đặt giá.");

        ensureBidEligible(sessionId,userId);
        ensureNotAssetOwner(sessionId,userId);
        BigDecimal current=amount(auction,"GiaHienTai"),step=amount(auction,"BuocGia");
        BigDecimal minimum=current.add(step);
        if(!AucRules.validBid(price,minimum,step))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Giá đặt không đúng bước giá. Mức hợp lệ tiếp theo là "+minimum.toPlainString()+" VND hoặc bội số bước giá tiếp theo.");

        LocalDateTime bidAcceptedAt=databaseNow();
        if(!bidAcceptedAt.isBefore(date(auction,"ThoiGianKetThucHienTai")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên đã hết thời gian; không tiếp nhận lượt đặt giá mới.");
        Long previous=auction.get("MaNguoiThang")==null?null:id(auction,"MaNguoiThang");
        long bidId=writeBid(sessionId,userId,price,"MANUAL",key);
        updateLeader(sessionId,userId,bidId,price);
        maybeExtend(sessionId,persistedBidTime(bidId));
        if(previous!=null&&previous.longValue()!=userId){
            sns.notifyUser(previous,"OUTBID","Bạn đã bị vượt giá",
                    "Có lượt giá cao hơn trong phiên "+sessionId,
                    "AUCTION",sessionId,"#/auctions/"+sessionId,"OUTBID-"+bidId);
        }

        processAutoBids(sessionId);
        hub.afterCommit(sessionId,"BID",Map.of("maPhien",sessionId,"giaDat",price,"loaiDatGia","MANUAL"));
        Map<String,Object> latest=jdbc.queryForMap("""
            SELECT GiaHienTai,MaNguoiThang,ThoiGianKetThucHienTai,TrangThai
            FROM dbo.PHIENDAUGIA WHERE MaPhien=?
            """,sessionId);
        return Map.of("maLuotGia",bidId,"giaDat",price,"giaHienTai",latest.get("GiaHienTai"),"replayed",false);
    }

    private void ensureNotAssetOwner(long sessionId,long userId){
        Long owner=jdbc.queryForObject("""
            SELECT t.MaNguoiDung
            FROM dbo.PHIENDAUGIA p
            JOIN dbo.YEUCAUDAUGIA y ON y.MaYeuCau=p.MaYeuCau
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
            WHERE p.MaPhien=?
            """,Long.class,sessionId);
        if(owner!=null&&owner.longValue()==userId)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Người bán không được đặt giá tài sản của chính mình.");
    }

    private long writeBid(long sid,long uid,BigDecimal price,String kind,String key){
        return V2Keys.insert(jdbc,"""
            INSERT INTO dbo.LUOTDATGIA(MaPhien,MaNguoiDung,GiaDat,LoaiDatGia,TrangThai,KhoaIdempotency)
            VALUES(?,?,?,?,'VALID',?)
            """,ps->{V2Keys.parameter(ps,1,sid);V2Keys.parameter(ps,2,uid);
                V2Keys.parameter(ps,3,price);V2Keys.parameter(ps,4,kind);V2Keys.parameter(ps,5,key);});
    }
    private void updateLeader(long sid,long uid,long bidId,BigDecimal price){
        jdbc.update("""
            UPDATE dbo.PHIENDAUGIA SET GiaHienTai=?,MaNguoiThang=?,MaLuotGiaCaoNhat=?,
                CapNhatLuc=SYSUTCDATETIME() WHERE MaPhien=?
            """,price,uid,bidId,sid);
    }
    private void maybeExtend(long sid,LocalDateTime acceptedAt){
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT ThoiGianKetThucHienTai
            FROM dbo.PHIENDAUGIA WHERE MaPhien=? AND TrangThai='ONGOING'
            """,sid);
        if(rows.isEmpty())return;
        LocalDateTime deadline=date(rows.get(0),"ThoiGianKetThucHienTai");
        if(!AucRules.extendThirtySeconds(acceptedAt,deadline))return;
        Timestamp acceptedTimestamp=Timestamp.valueOf(acceptedAt);
        int changed=jdbc.update("""
            UPDATE dbo.PHIENDAUGIA
            SET ThoiGianKetThucHienTai=DATEADD(SECOND,30,?),
                SoLanGiaHan=SoLanGiaHan+1,CapNhatLuc=SYSUTCDATETIME()
            WHERE MaPhien=? AND TrangThai='ONGOING'
              AND ThoiGianKetThucHienTai>?
              AND DATEDIFF(MILLISECOND,?,ThoiGianKetThucHienTai)<=30000
            """,acceptedTimestamp,sid,acceptedTimestamp,acceptedTimestamp);
        if(changed==1){
            Timestamp newDeadline=jdbc.queryForObject(
                    "SELECT ThoiGianKetThucHienTai FROM dbo.PHIENDAUGIA WHERE MaPhien=?",Timestamp.class,sid);
            recordAuctionAudit(sid,null,"EXTEND","ONGOING","ONGOING",
                    "Lượt đặt giá hợp lệ trong 30 giây cuối",30000L);
            hub.afterCommit(sid,"EXTENSION",Map.of("secondsRemaining",30,
                    "deadline",newDeadline==null?"":newDeadline.toLocalDateTime().toString()));
        }
    }

    /**
     * SRS AUC-BR-10..17: determine the winning active proxy and write only the
     * smallest legal price needed to stay ahead of the next competing maximum.
     * MaxBidAmount is never returned or broadcast.
     */
    private void processAutoBids(long sid){
        Map<String,Object> session=jdbc.queryForMap("""
            SELECT GiaKhoiDiem,GiaHienTai,BuocGia,MaNguoiThang,TrangThai,
                   ThoiGianKetThucHienTai,SYSUTCDATETIME() AS ServerNow
            FROM dbo.PHIENDAUGIA WHERE MaPhien=?
            """,sid);
        LocalDateTime dbNow=serverNow(session);
        if(!"ONGOING".equals(session.get("TrangThai"))
                ||!dbNow.isBefore(date(session,"ThoiGianKetThucHienTai")))return;

        List<Map<String,Object>> caps=jdbc.queryForList("""
            SELECT d.MaNguoiDung,d.GiaToiDa,d.NgayTao
            FROM dbo.DATGIATUDONG d WITH(UPDLOCK,HOLDLOCK)
            JOIN dbo.DANGKYTHAMGIADAUGIA g
              ON g.MaPhien=d.MaPhien AND g.MaNguoiDung=d.MaNguoiDung
             AND g.TrangThaiDieuKien='ELIGIBLE'
            JOIN dbo.KHOANKHOATIENCOC h
              ON h.MaKhoanKhoa=g.MaKhoanKhoa AND h.MaPhien=d.MaPhien
             AND h.TrangThai='ACTIVE'
            WHERE d.MaPhien=? AND d.TrangThai='ACTIVE'
            ORDER BY d.GiaToiDa DESC,d.NgayTao ASC,d.MaNguoiDung ASC
            """,sid);
        if(caps.isEmpty())return;

        Map<String,Object> top=caps.get(0);
        long topUser=id(top,"MaNguoiDung");
        Long currentLeader=session.get("MaNguoiThang")==null?null:id(session,"MaNguoiThang");

        BigDecimal topCap=amount(top,"GiaToiDa");
        BigDecimal current=amount(session,"GiaHienTai");
        BigDecimal step=amount(session,"BuocGia");
        BigDecimal starting=amount(session,"GiaKhoiDiem");
        BigDecimal target=current.add(step);
        BigDecimal secondLowerCap=null;

        // Equal caps are resolved by the earlier server-created configuration;
        // an equal later cap cannot outbid the earlier bidder.
        for(int i=1;i<caps.size();i++){
            BigDecimal competingCap=amount(caps.get(i),"GiaToiDa");
            if(competingCap.compareTo(topCap)<0){
                secondLowerCap=competingCap;
                break;
            }
        }
        if(secondLowerCap!=null){
            BigDecimal overCompetitor=AucRules.nextStepAbove(secondLowerCap,starting,step);
            if(overCompetitor.compareTo(target)>0)target=overCompetitor;
        }
        // If the proxy leader already owns the current high bid, only raise its
        // recorded price when a lower competing cap would otherwise overtake it.
        if(currentLeader!=null&&currentLeader.longValue()==topUser
                &&(secondLowerCap==null||secondLowerCap.compareTo(current)<=0)){
            if(current.add(step).compareTo(topCap)>0){
                jdbc.update("UPDATE dbo.DATGIATUDONG SET TrangThai='EXHAUSTED',NgayCapNhat=SYSUTCDATETIME() WHERE MaPhien=? AND MaNguoiDung=? AND TrangThai='ACTIVE'",sid,topUser);
            }
            return;
        }
        if(target.compareTo(topCap)>0){
            jdbc.update("UPDATE dbo.DATGIATUDONG SET TrangThai='EXHAUSTED',NgayCapNhat=SYSUTCDATETIME() WHERE MaPhien=? AND MaNguoiDung=? AND TrangThai='ACTIVE'",sid,topUser);
            return;
        }

        LocalDateTime bidAcceptedAt=databaseNow();
        Map<String,Object> finalWindow=jdbc.queryForMap("""
            SELECT TrangThai,ThoiGianKetThucHienTai FROM dbo.PHIENDAUGIA WHERE MaPhien=?
            """,sid);
        if(!"ONGOING".equals(finalWindow.get("TrangThai"))
                ||!bidAcceptedAt.isBefore(date(finalWindow,"ThoiGianKetThucHienTai")))return;
        long previous=currentLeader==null?0L:currentLeader;
        String key="AUTO-"+UUID.randomUUID();
        long autoBidId=writeBid(sid,topUser,target,"AUTO",key);
        updateLeader(sid,topUser,autoBidId,target);
        if(target.add(step).compareTo(topCap)>0){
            jdbc.update("UPDATE dbo.DATGIATUDONG SET TrangThai='EXHAUSTED',NgayCapNhat=SYSUTCDATETIME() WHERE MaPhien=? AND MaNguoiDung=? AND TrangThai='ACTIVE'",sid,topUser);
        }
        maybeExtend(sid,persistedBidTime(autoBidId));
        if(previous>0&&previous!=topUser){
            sns.notifyUser(previous,"OUTBID","Bạn đã bị vượt giá tự động",
                    "Phiên "+sid+" có lượt Auto-bid hợp lệ mới.",
                    "AUCTION",sid,"#/auctions/"+sid,"AUTO-OUTBID-"+autoBidId);
        }
        hub.afterCommit(sid,"BID",Map.of("maPhien",sid,"giaDat",target,"loaiDatGia","AUTO"));
    }

    @Transactional
    public void configureAuto(long userId,long sid,BigDecimal cap){
        access.role(userId,"BIDDER",true);
        BigDecimal ceiling=V2Money.positive(cap);
        Map<String,Object> session=locked(sid);
        LocalDateTime currentTime=serverNow(session);
        if(!"ONGOING".equals(session.get("TrangThai"))
                ||!currentTime.isBefore(date(session,"ThoiGianKetThucHienTai")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Chỉ được cấu hình Auto-bid khi phiên đang ONGOING và còn thời gian.");
        ensureBidEligible(sid,userId);
        ensureNotAssetOwner(sid,userId);
        BigDecimal minimum=amount(session,"GiaHienTai").add(amount(session,"BuocGia"));
        if(ceiling.compareTo(minimum)<0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Giá tối đa Auto-bid phải từ "+minimum.toPlainString()+" VND trở lên.");

        List<Map<String,Object>> existing=jdbc.queryForList("""
            SELECT GiaToiDa,TrangThai FROM dbo.DATGIATUDONG WITH(UPDLOCK,HOLDLOCK)
            WHERE MaPhien=? AND MaNguoiDung=?
            """,sid,userId);
        BigDecimal highestAutoBid=jdbc.queryForObject("""
            SELECT MAX(GiaDat) FROM dbo.LUOTDATGIA
            WHERE MaPhien=? AND MaNguoiDung=? AND LoaiDatGia='AUTO' AND TrangThai='VALID'
            """,BigDecimal.class,sid,userId);
        if(highestAutoBid!=null&&ceiling.compareTo(highestAutoBid)<0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Giá tối đa không được thấp hơn mức Auto-bid cao nhất hệ thống đã ghi nhận.");

        if(!existing.isEmpty()){
            BigDecimal oldCap=amount(existing.get(0),"GiaToiDa");
            if(ceiling.compareTo(oldCap)<0
                    &&!AucRules.canReduceOrCancelAutoBid(currentTime,date(session,"ThoiGianKetThucHienTai")))
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Không được giảm giá tối đa Auto-bid trong 30 giây cuối.");
            jdbc.update("""
                UPDATE dbo.DATGIATUDONG
                SET GiaToiDa=?,TrangThai='ACTIVE',NgayCapNhat=SYSUTCDATETIME(),HuyLuc=NULL
                WHERE MaPhien=? AND MaNguoiDung=?
                """,ceiling,sid,userId);
        }else{
            jdbc.update("""
                INSERT INTO dbo.DATGIATUDONG(MaPhien,MaNguoiDung,GiaToiDa,TrangThai)
                VALUES(?,?,?,'ACTIVE')
                """,sid,userId,ceiling);
        }
        processAutoBids(sid);
        hub.afterCommit(sid,"AUTO_BID_CONFIGURED",Map.of("maPhien",sid));
    }

    @Transactional(readOnly=true)
    public Map<String,Object> myAutoBid(long userId,long sid){
        access.role(userId,"BIDDER",true);
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT MaPhien,MaNguoiDung,GiaToiDa,TrangThai,NgayTao,NgayCapNhat,HuyLuc
            FROM dbo.DATGIATUDONG
            WHERE MaPhien=? AND MaNguoiDung=?
            """,sid,userId);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Chưa cấu hình Auto-bid.");
        return rows.get(0);
    }

    @Transactional
    public void cancelAuto(long userId,long sid){
        access.role(userId,"BIDDER",true);
        Map<String,Object> session=locked(sid);
        LocalDateTime currentTime=serverNow(session);
        if(!"ONGOING".equals(session.get("TrangThai"))
                ||!currentTime.isBefore(date(session,"ThoiGianKetThucHienTai")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Chỉ được hủy Auto-bid khi phiên đang ONGOING.");
        if(!AucRules.canReduceOrCancelAutoBid(currentTime,date(session,"ThoiGianKetThucHienTai")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Không được hủy Auto-bid trong 30 giây cuối.");
        int changed=jdbc.update("""
            UPDATE dbo.DATGIATUDONG
            SET TrangThai='CANCELED',HuyLuc=SYSUTCDATETIME(),NgayCapNhat=SYSUTCDATETIME()
            WHERE MaPhien=? AND MaNguoiDung=? AND TrangThai='ACTIVE'
            """,sid,userId);
        if(changed!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy cấu hình Auto-bid đang hoạt động.");
        hub.afterCommit(sid,"AUTO_BID_CANCELED",Map.of("maPhien",sid));
    }

    @Transactional
    public Map<String,Object> finishAdmin(long adminId,long sid){
        access.role(adminId,"ADMIN",false);return finish(sid,false,adminId);
    }
    @Transactional
    public Map<String,Object> finishSystem(long sid){return finish(sid,true,null);}
    private Map<String,Object> finish(long sid,boolean onlyExpired,Long actorId){
        Map<String,Object> r=locked(sid);
        String currentStatus=String.valueOf(r.get("TrangThai"));
        LocalDateTime currentTime=serverNow(r);
        boolean deadlineReached=!currentTime.isBefore(date(r,"ThoiGianKetThucHienTai"));
        boolean expiredUpcoming=onlyExpired&&"UPCOMING".equals(currentStatus)&&deadlineReached;
        if(!"ONGOING".equals(currentStatus)&&!expiredUpcoming)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên không ở trạng thái có thể kết thúc.");
        if(!deadlineReached)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phiên chưa hết thời gian.");

        Long winner=r.get("MaNguoiThang")==null?null:id(r,"MaNguoiThang");
        BigDecimal price=amount(r,"GiaHienTai");
        BigDecimal reserve=r.get("GiaDuTru")==null?null:amount(r,"GiaDuTru");
        boolean hasValidBid=!expiredUpcoming&&r.get("MaLuotGiaCaoNhat")!=null&&winner!=null;
        boolean reserveMet=reserve==null||price.compareTo(reserve)>=0;
        boolean sold=hasValidBid&&reserveMet;
        String reason=!hasValidBid?"NO_VALID_BID":(reserveMet?"SOLD":"RESERVE_NOT_MET");

        jdbc.update("""
            UPDATE dbo.PHIENDAUGIA SET TrangThai='ENDED',KetThucLuc=SYSUTCDATETIME(),
                LyDoKetThuc=?,MaNguoiThang=CASE WHEN ?=1 THEN MaNguoiThang ELSE NULL END,
                CapNhatLuc=SYSUTCDATETIME() WHERE MaPhien=?
            """,reason,sold?1:0,sid);
        recordAuctionAudit(sid,actorId,"FINISH",currentStatus,"ENDED",reason,null);
        if(sold){
            orders.createFromAuction(sid,winner,id(r,"MaLuotGiaCaoNhat"),price);
            sns.notifyUser(winner,"RESULT","Bạn đã thắng đấu giá",
                    "Vui lòng kiểm tra đơn hàng từ phiên "+sid,
                    "AUCTION",sid,"#/orders","AUCTION-WINNER-"+sid);
        }
        pay.releaseUnwonDeposits(sid,sold?winner:null);
        Long seller=jdbc.queryForObject("""
            SELECT t.MaNguoiDung FROM dbo.PHIENDAUGIA p
            JOIN dbo.YEUCAUDAUGIA y ON y.MaYeuCau=p.MaYeuCau
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
            WHERE p.MaPhien=?
            """,Long.class,sid);
        if(seller!=null){
            sns.notifyUser(seller,"RESULT",sold?"Tài sản đã đấu giá thành công":"Phiên đấu giá đã kết thúc",
                sold?"Phiên #"+sid+" có người trúng; vui lòng theo dõi đơn hàng.":
                     "Phiên #"+sid+" kết thúc nhưng chưa xác định người thắng hợp lệ.",
                "AUCTION",sid,"#/auctions/"+sid,"AUCTION-END-SELLER-"+sid);
        }
        hub.afterCommit(sid,"STATE",Map.of("status","ENDED","sold",sold,"reason",reason));
        return Map.of("maPhien",sid,"trangThai","ENDED","sold",sold,"lyDoKetThuc",reason);
    }
    @Transactional(readOnly=true)
    public List<Map<String,Object>> bids(long sid,int page,int size){
        detail(sid);
        int p=Math.max(0,page),s=Math.max(1,Math.min(100,size));
        List<Map<String,Object>> rows=jdbc.queryForList("""
            ;WITH RankedBids AS
            (
                SELECT l.MaLuotGia,l.GiaDat,l.LoaiDatGia,l.ThoiGianDat,
                       ROW_NUMBER() OVER(ORDER BY l.MaLuotGia ASC) AS ThuTuLuot,
                       profile.HoTen AS HoTenNguoiDat,
                       account.Email AS EmailNguoiDat,
                       account.SoDienThoai AS SoDienThoaiNguoiDat
                FROM dbo.LUOTDATGIA l
                LEFT JOIN dbo.NGUOIDUNG account ON account.MaNguoiDung=l.MaNguoiDung
                LEFT JOIN dbo.HOSONGUOIDUNG profile ON profile.MaNguoiDung=l.MaNguoiDung
                WHERE l.MaPhien=? AND l.TrangThai='VALID'
            )
            SELECT MaLuotGia,GiaDat,LoaiDatGia,ThoiGianDat,ThuTuLuot,
                   HoTenNguoiDat,EmailNguoiDat,SoDienThoaiNguoiDat
            FROM RankedBids
            ORDER BY MaLuotGia DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,sid,(long)p*s,s);

        // Never expose raw email/phone/name to a public auction-history response.
        List<Map<String,Object>> result=new ArrayList<>(rows.size());
        for(Map<String,Object> row:rows){
            Map<String,Object> safe=new LinkedHashMap<>();
            safe.put("MaLuotGia",row.get("MaLuotGia"));
            safe.put("GiaDat",row.get("GiaDat"));
            safe.put("LoaiDatGia",row.get("LoaiDatGia"));
            safe.put("ThoiGianDat",row.get("ThoiGianDat"));
            safe.put("ThuTuLuot",row.get("ThuTuLuot"));
            safe.put("NguoiDatGiaHienThi",maskBidderIdentity(
                    stringValue(row.get("HoTenNguoiDat")),
                    stringValue(row.get("EmailNguoiDat")),
                    stringValue(row.get("SoDienThoaiNguoiDat"))));
            result.add(safe);
        }
        return result;
    }

    static String maskBidderIdentity(String fullName,String email,String phone){
        if(fullName!=null&&!fullName.isBlank()){
            String[] words=fullName.trim().replaceAll("\\s+"," ").split(" ");
            String first=words[0];
            if(words.length==1)return first.substring(0,1)+"***";
            String last=words[words.length-1];
            return first+" "+last.substring(0,1)+"***";
        }
        if(email!=null&&!email.isBlank()){
            String value=email.trim();
            int at=value.lastIndexOf('@');
            if(at>0){
                String local=value.substring(0,at),domain=value.substring(at);
                String masked=local.length()<=1?local.substring(0,1)+"*":
                        local.substring(0,1)+"*".repeat(Math.max(3,local.length()-2))+local.substring(local.length()-1);
                return masked+domain;
            }
        }
        if(phone!=null&&!phone.isBlank()){
            String value=phone.trim().replaceAll("\\s+","");
            if(value.length()<=4)return value.substring(0,1)+"***";
            return value.substring(0,2)+"*".repeat(Math.max(4,value.length()-4))
                    +value.substring(value.length()-2);
        }
        return "Người tham gia";
    }

    private static String stringValue(Object value){
        return value==null?null:String.valueOf(value);
    }
    @Transactional(readOnly=true)
    public Map<String,Object> myRegistration(long userId,long sid){
        Long owner=jdbc.queryForObject("""
            SELECT t.MaNguoiDung
            FROM dbo.PHIENDAUGIA p
            JOIN dbo.YEUCAUDAUGIA y ON y.MaYeuCau=p.MaYeuCau
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
            WHERE p.MaPhien=?
            """,Long.class,sid);
        var found=jdbc.queryForList("""
            SELECT g.MaPhien,g.MaKhoanKhoa,g.TrangThaiDieuKien,g.NgayDangKy,
                   h.TrangThai AS TrangThaiCoc
            FROM dbo.DANGKYTHAMGIADAUGIA g
            LEFT JOIN dbo.KHOANKHOATIENCOC h ON h.MaKhoanKhoa=g.MaKhoanKhoa
            WHERE g.MaPhien=? AND g.MaNguoiDung=?
            """,sid,userId);
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("LaChuTaiSan",owner!=null&&owner.longValue()==userId);
        result.put("DaDangKy",!found.isEmpty());
        if(!found.isEmpty())result.putAll(found.get(0));
        return result;
    }
}
