package com.huebid.backend.integrated.ord;

import com.huebid.backend.integrated.common.V2Access;
import com.huebid.backend.integrated.common.V2Keys;
import com.huebid.backend.integrated.sns.SnsService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import org.springframework.core.io.Resource;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrdService {
    private final JdbcTemplate jdbc; private final V2Access access;private final SnsService sns;
    private final OrdEvidenceStore evidenceStore;
    private final Environment env;
    public OrdService(JdbcTemplate jdbc,V2Access access,SnsService sns,
                      OrdEvidenceStore evidenceStore,Environment env){
        this.jdbc=jdbc;this.access=access;this.sns=sns;this.evidenceStore=evidenceStore;this.env=env;
    }
    public boolean demoDeliveryEnabled(){
        return env.acceptsProfiles(Profiles.of("dev")) &&
            Boolean.parseBoolean(env.getProperty("huebid.orders.demo-delivery-enabled","false"));
    }
    private static long id(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
    private Map<String,Object> order(long id){
        var rows=jdbc.queryForList("SELECT * FROM dbo.DONHANG WHERE MaDonHang=?",id);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Order not found");
        return rows.get(0);
    }
    private Map<String,Object> lock(long id){
        var rows=jdbc.queryForList("SELECT * FROM dbo.DONHANG WITH(UPDLOCK,HOLDLOCK) WHERE MaDonHang=?",id);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Order not found");
        return rows.get(0);
    }
    private Map<String,Object> partyInfo(long userId){
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT u.MaNguoiDung,
                COALESCE(NULLIF(p.HoTen,N''),NULLIF(u.TenDangNhap,N''),N'Người dùng') AS HoTen,
                u.Email,u.SoDienThoai,p.DiaChiGiaoHang
            FROM dbo.NGUOIDUNG u
            LEFT JOIN dbo.HOSONGUOIDUNG p ON p.MaNguoiDung=u.MaNguoiDung
            WHERE u.MaNguoiDung=?
            """,userId);
        return rows.isEmpty()?Map.of():rows.get(0);
    }
    /** Must be invoked by AUC at session close in the SAME transaction. */
    public long createFromAuction(long sid,long buyer,long winningBid,BigDecimal price){
        List<Map<String,Object>> prev=jdbc.queryForList("SELECT MaDonHang FROM dbo.DONHANG WHERE MaPhien=?",sid);
        if(!prev.isEmpty())return id(prev.get(0),"MaDonHang");
        var rows=jdbc.queryForList("""
            SELECT t.MaTaiSan,t.MaNguoiDung AS Seller, h.MaKhoanKhoa,h.SoTienDatCoc
            FROM dbo.PHIENDAUGIA p
            JOIN dbo.YEUCAUDAUGIA y ON y.MaYeuCau=p.MaYeuCau
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=y.MaTaiSan
            JOIN dbo.DANGKYTHAMGIADAUGIA reg ON reg.MaPhien=p.MaPhien AND reg.MaNguoiDung=?
            JOIN dbo.KHOANKHOATIENCOC h ON h.MaKhoanKhoa=reg.MaKhoanKhoa AND h.TrangThai='ACTIVE'
            WHERE p.MaPhien=?
            """,buyer,sid);
        if(rows.size()!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"Winning deposit missing");
        var r=rows.get(0);
        BigDecimal deposit=(BigDecimal)r.get("SoTienDatCoc");
        if(deposit.compareTo(price)>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Winning deposit exceeds sale price");
        long seller=id(r,"Seller"),asset=id(r,"MaTaiSan"),holdId=id(r,"MaKhoanKhoa");
        long orderId=V2Keys.insert(jdbc,"""
            INSERT INTO dbo.DONHANG(MaPhien,MaTaiSan,MaNguoiMua,MaNguoiBan,MaLuotGiaThang,
                MaKhoanCoc,GiaTrung,TienCoc,SoTienConLai,TrangThaiDonHang,TrangThaiThanhToan,HanThanhToan)
            VALUES(?,?,?,?,?,?,?,?,?,'CREATED','UNPAID',DATEADD(DAY,3,SYSUTCDATETIME()))
            """,ps->{V2Keys.parameter(ps,1,sid);V2Keys.parameter(ps,2,asset);
                V2Keys.parameter(ps,3,buyer);V2Keys.parameter(ps,4,seller);
                V2Keys.parameter(ps,5,winningBid);V2Keys.parameter(ps,6,holdId);
                V2Keys.parameter(ps,7,price);V2Keys.parameter(ps,8,deposit);
                V2Keys.parameter(ps,9,price.subtract(deposit));});
        sns.notifyUser(seller,"RESULT","Có tài sản được đấu giá thành công",
            "Đơn hàng "+orderId+" được tạo, đang chờ thanh toán.","ORDER",orderId,
            "#/orders/"+orderId,"ORDER-CREATED-SELLER-"+orderId);
        sns.notifyUser(buyer,"RESULT","Bạn có đơn hàng thắng đấu giá",
            "Đơn hàng "+orderId+" cần thanh toán đúng hạn.","ORDER",orderId,
            "#/orders/"+orderId,"ORDER-CREATED-BUYER-"+orderId);
        return orderId;
    }
    @Transactional(readOnly=true)
    public List<Map<String,Object>> mine(long uid,int page,int size){
        int p=Math.max(0,page),s=Math.max(1,Math.min(100,size));
        String select = """
            SELECT o.MaDonHang,o.MaPhien,o.MaTaiSan,o.MaNguoiMua,o.MaNguoiBan,
                 t.TenTaiSan,o.GiaTrung,o.TienCoc,o.SoTienConLai,o.TrangThaiDonHang,
                 o.TrangThaiThanhToan,o.TrangThaiGiaiNgan,o.HanThanhToan,o.NgayTao,
                 COALESCE(NULLIF(bp.HoTen,N''),NULLIF(bu.TenDangNhap,N''),N'Người mua') AS TenNguoiMua,
                 bu.Email AS EmailNguoiMua,bu.SoDienThoai AS SoDienThoaiNguoiMua,
                 COALESCE(NULLIF(sp.HoTen,N''),NULLIF(su.TenDangNhap,N''),N'Người bán') AS TenNguoiBan,
                 su.Email AS EmailNguoiBan,su.SoDienThoai AS SoDienThoaiNguoiBan,
                 img.MaTepTaiSan AS MaAnhDaiDien
            FROM dbo.DONHANG o
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=o.MaTaiSan
            JOIN dbo.NGUOIDUNG bu ON bu.MaNguoiDung=o.MaNguoiMua
            LEFT JOIN dbo.HOSONGUOIDUNG bp ON bp.MaNguoiDung=bu.MaNguoiDung
            JOIN dbo.NGUOIDUNG su ON su.MaNguoiDung=o.MaNguoiBan
            LEFT JOIN dbo.HOSONGUOIDUNG sp ON sp.MaNguoiDung=su.MaNguoiDung
            OUTER APPLY (
                SELECT TOP (1) f.MaTepTaiSan
                FROM dbo.TEPTAISAN f
                JOIN dbo.YEUCAUDAUGIA y ON y.MaTaiSan=f.MaTaiSan AND y.TrangThaiYeuCau='APPROVED'
                JOIN dbo.DANHMUCTAISAN dm ON dm.MaDanhMuc=t.MaDanhMuc AND dm.DangHoatDong=1
                WHERE f.MaTaiSan=o.MaTaiSan AND f.CongKhai=1 AND f.LoaiTep='IMAGE'
                  AND t.CongKhai=1
                ORDER BY f.ThuTuHienThi,f.MaTepTaiSan
            ) img
            """;
        if (access.isActiveAdmin(uid)) {
            return jdbc.queryForList(select + """
                ORDER BY o.MaDonHang DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
                """, (long)p*s, s);
        }
        return jdbc.queryForList(select + """
            WHERE o.MaNguoiMua=? OR o.MaNguoiBan=?
            ORDER BY o.MaDonHang DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,uid,uid,(long)p*s,s);
    }
    @Transactional(readOnly=true)
    public Map<String,Object> detail(long uid,long orderId){
        access.orderParty(uid,orderId);
        Map<String,Object> o=order(orderId);
        var shipping=jdbc.queryForList("""
            SELECT MaVanChuyen,ChieuVanChuyen,MaVanDon,DonViVanChuyen,TrangThai,
                 NgayGui,NgayGiaoThucTe FROM dbo.VANCHUYEN WHERE MaDonHang=?
            ORDER BY MaVanChuyen DESC
            """,orderId);
        var disputes=jdbc.queryForList("""
            SELECT MaTranhChap,LoaiTranhChap,LyDo,TrangThai,KetLuan,NgayTao,NgayCapNhat
            FROM dbo.TRANHCHAP WHERE MaDonHang=? ORDER BY MaTranhChap DESC
            """,orderId);
        var ratings=jdbc.queryForList("""
            SELECT r.MaNguoiDanhGia,r.DiemSo,r.BinhLuan,r.NgayTao,
                   COALESCE(NULLIF(p.HoTen,N''),NULLIF(u.TenDangNhap,N''),N'Người dùng') AS TenNguoiDanhGia
            FROM dbo.DANHGIAGIAODICH r
            JOIN dbo.NGUOIDUNG u ON u.MaNguoiDung=r.MaNguoiDanhGia
            LEFT JOIN dbo.HOSONGUOIDUNG p ON p.MaNguoiDung=u.MaNguoiDung
            WHERE r.MaDonHang=? ORDER BY r.NgayTao DESC
            """,orderId);
        var asset=jdbc.queryForMap("""
            SELECT t.TenTaiSan,t.MaTaiSan FROM dbo.TAISANDAUGIA t WHERE t.MaTaiSan=?
            """,id(o,"MaTaiSan"));
        var imageFiles=jdbc.queryForList("""
            SELECT TOP (8) f.MaTepTaiSan,f.LoaiMIME,f.ThuTuHienThi
            FROM dbo.TEPTAISAN f
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=f.MaTaiSan
            JOIN dbo.DANHMUCTAISAN dm ON dm.MaDanhMuc=t.MaDanhMuc AND dm.DangHoatDong=1
            JOIN dbo.YEUCAUDAUGIA y ON y.MaTaiSan=t.MaTaiSan AND y.TrangThaiYeuCau='APPROVED'
            WHERE f.MaTaiSan=? AND f.CongKhai=1 AND f.LoaiTep='IMAGE' AND t.CongKhai=1
            ORDER BY f.ThuTuHienThi,f.MaTepTaiSan
            """,id(o,"MaTaiSan"));
        var payments=jdbc.queryForList("""
            SELECT MaGiaoDichThanhToan,SoTien,LoaiGiaoDich,TrangThai,PhuongThucTT,
                   MaGiaoDichCong,NgayTao,NgayCapNhat
            FROM dbo.GIAODICHTHANHTOAN
            WHERE MaDonHang=? ORDER BY MaGiaoDichThanhToan DESC
            """,orderId);
        var buyerInfo=partyInfo(id(o,"MaNguoiMua"));
        var sellerInfo=partyInfo(id(o,"MaNguoiBan"));
        var shippingEvidence=jdbc.queryForList("""
            SELECT b.MaBangChung,b.MaVanChuyen,b.LoaiBangChung,b.LoaiMIME,b.NgayTao
            FROM dbo.BANGCHUNGVANCHUYEN b JOIN dbo.VANCHUYEN v ON v.MaVanChuyen=b.MaVanChuyen
            WHERE v.MaDonHang=? ORDER BY b.MaBangChung DESC
            """,orderId);
        var disputeEvidence=jdbc.queryForList("""
            SELECT b.MaBangChungTranhChap,b.MaTranhChap,b.LoaiBangChung,b.LoaiMIME,b.NgayTao
            FROM dbo.BANGCHUNGTRANHCHAP b JOIN dbo.TRANHCHAP t ON t.MaTranhChap=b.MaTranhChap
            WHERE t.MaDonHang=? ORDER BY b.MaBangChungTranhChap DESC
            """,orderId);
        // Never return private evidence storage paths; party contact details are visible only to order parties and ADMIN.
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("order",o);
        result.put("shipping",shipping);
        result.put("disputes",disputes);
        result.put("ratings",ratings);
        result.put("shippingEvidence",shippingEvidence);
        result.put("disputeEvidence",disputeEvidence);
        result.put("payments",payments);
        result.put("imageFiles",imageFiles);
        result.put("buyerInfo",buyerInfo);
        result.put("sellerInfo",sellerInfo);
        result.put("productName",String.valueOf(asset.get("TenTaiSan")));
        result.put("isBuyer",id(o,"MaNguoiMua")==uid);
        result.put("isSeller",id(o,"MaNguoiBan")==uid);
        result.put("isAdmin",access.isActiveAdmin(uid));
        return result;
    }
    @Transactional
    public void ship(long seller,long orderId,String tracking,String carrier,MultipartFile evidence){
        var o=lock(orderId);
        if(id(o,"MaNguoiBan")!=seller)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Seller only");
        if(!"PAID".equals(o.get("TrangThaiThanhToan"))||!"CONFIRMED".equals(o.get("TrangThaiDonHang")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Order must be paid and confirmed");
        if(tracking==null||tracking.isBlank()||tracking.length()>100||carrier==null||carrier.isBlank()||carrier.length()>150)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid shipment details");
        long shipmentId=V2Keys.insert(jdbc,"""
            INSERT INTO dbo.VANCHUYEN(MaDonHang,MaNguoiDung,ChieuVanChuyen,MaVanDon,
                  DonViVanChuyen,TrangThai,NgayGui)
            VALUES(?,?,'OUTBOUND',?,?,'SHIPPED',SYSUTCDATETIME())
            """,ps->{V2Keys.parameter(ps,1,orderId);V2Keys.parameter(ps,2,seller);
                V2Keys.parameter(ps,3,tracking.trim());V2Keys.parameter(ps,4,carrier.trim());});
        var stored=evidenceStore.store(evidence,"shipment",orderId,false);
        jdbc.update("""
            INSERT INTO dbo.BANGCHUNGVANCHUYEN(MaVanChuyen,MaNguoiDung,LoaiBangChung,
                MoTa,DuongDan,LoaiMIME)
            VALUES(?,?,'SHIPMENT',N'Bằng chứng bàn giao',?,?)
            """,shipmentId,seller,stored.relativePath(),stored.mime());
        jdbc.update("UPDATE dbo.DONHANG SET TrangThaiDonHang='SHIPPED',NgayCapNhat=SYSUTCDATETIME() WHERE MaDonHang=?",orderId);
        sns.notifyUser(id(o,"MaNguoiMua"),"RESULT","Đơn hàng đang vận chuyển",
            "Mã đơn "+orderId+" đã được bàn giao.","ORDER",orderId,"#/orders/"+orderId,"ORDER-SHIPPED-"+orderId);
    }
    /** For black-box demo, seller attests courier's delivery from SHIPPED to DELIVERED.
     * For production, replace this with authenticated courier callback and delivery proof. */
    @Transactional
    public void markDelivered(long seller,long orderId){
        if(!demoDeliveryEnabled())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Demo delivery confirmation is disabled; use a verified courier integration in production");
        Map<String,Object> o=lock(orderId);
        if(id(o,"MaNguoiBan")!=seller)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Seller only");
        if(!"SHIPPED".equals(o.get("TrangThaiDonHang")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Shipment must be SHIPPED");
        jdbc.update("UPDATE dbo.DONHANG SET TrangThaiDonHang='DELIVERED',NgayNhanHang=SYSUTCDATETIME(),NgayCapNhat=SYSUTCDATETIME() WHERE MaDonHang=?",orderId);
        jdbc.update("""
            UPDATE dbo.VANCHUYEN SET TrangThai='DELIVERED',NgayGiaoThucTe=SYSUTCDATETIME()
            WHERE MaDonHang=? AND ChieuVanChuyen='OUTBOUND' AND TrangThai='SHIPPED'
            """,orderId);
        sns.notifyUser(id(o,"MaNguoiMua"),"ORDER","Đơn hàng đã được báo giao",
            "Đơn hàng "+orderId+" đã được báo giao. Bạn có 72 giờ để xác nhận hoặc gửi tranh chấp.",
            "ORDER",orderId,"#/orders/"+orderId,"ORDER-DELIVERED-BUYER-"+orderId);
    }

    /** Buyer confirms delivered goods; completes order immediately, but disbursement awaits audited settlement. */
    @Transactional
    public void delivered(long buyer,long orderId){
        Map<String,Object> o=lock(orderId);
        if(id(o,"MaNguoiMua")!=buyer)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Buyer only");
        if(!"DELIVERED".equals(o.get("TrangThaiDonHang")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Order must be DELIVERED");
        int changed=jdbc.update("""
            UPDATE dbo.DONHANG SET TrangThaiDonHang='COMPLETED',NgayHoanTat=SYSUTCDATETIME(),
                 NgayCapNhat=SYSUTCDATETIME()
            WHERE MaDonHang=? AND TrangThaiDonHang='DELIVERED'
              AND NOT EXISTS(SELECT 1 FROM dbo.TRANHCHAP WHERE MaDonHang=?
                AND TrangThai NOT IN('RESOLVED','CLOSED'))
            """,orderId,orderId);
        if(changed!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Open dispute blocks completion");
        for(long receiver:new long[]{buyer,id(o,"MaNguoiBan")})
            sns.notifyUser(receiver,"ORDER","Đơn hàng hoàn tất",
                "Đơn hàng "+orderId+" đã được người mua xác nhận; giải ngân đang chờ đối soát.",
                "ORDER",orderId,"#/orders/"+orderId,"ORDER-CONFIRMED-RECEIVED-"+orderId+"-"+receiver);
    }
    @Transactional
    public long dispute(long userId,long orderId,String kind,String reason,MultipartFile evidence){
        var o=lock(orderId);
        long buyer=id(o,"MaNguoiMua"),seller=id(o,"MaNguoiBan");
        if(userId!=buyer&&userId!=seller)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Order party only");
        if(reason==null||reason.trim().length()<20||reason.length()>4000||kind==null||kind.isBlank()||kind.length()>100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Dispute type and reason required");
        String status=String.valueOf(o.get("TrangThaiDonHang"));
        if(!"PAID".equals(o.get("TrangThaiThanhToan")) || !"DELIVERED".equals(status))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Dispute requires a delivered, paid order");
        Integer inWindow=jdbc.queryForObject("""
            SELECT CASE WHEN NgayNhanHang IS NOT NULL AND
                NgayNhanHang>DATEADD(HOUR,-72,SYSUTCDATETIME()) THEN 1 ELSE 0 END
            FROM dbo.DONHANG WHERE MaDonHang=?
            """,Integer.class,orderId);
        if(inWindow==null||inWindow!=1)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"72-hour dispute window expired");
        Long open=jdbc.queryForObject("""
            SELECT COUNT_BIG(*) FROM dbo.TRANHCHAP WHERE MaDonHang=? AND TrangThai NOT IN('RESOLVED','CLOSED')
            """,Long.class,orderId);
        if(open!=null && open>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Open dispute already exists");
        long other=userId==buyer?seller:buyer;
        long disputeId=V2Keys.insert(jdbc,"""
            INSERT INTO dbo.TRANHCHAP(MaDonHang,MaNguoiMoTranhChap,MaBenLienQuan,LoaiTranhChap,LyDo,TrangThai)
            VALUES(?,?,?,?,?,'OPEN')
            """,ps->{V2Keys.parameter(ps,1,orderId);V2Keys.parameter(ps,2,userId);
                V2Keys.parameter(ps,3,other);V2Keys.parameter(ps,4,kind);V2Keys.parameter(ps,5,reason);});
        var stored=evidenceStore.store(evidence,"dispute",orderId,true);
        jdbc.update("""
            INSERT INTO dbo.BANGCHUNGTRANHCHAP(MaTranhChap,MaNguoiDung,LoaiBangChung,
                   DuongDan,LoaiMIME,MoTa)
            VALUES(?,?,'DISPUTE',?,?,N'Bằng chứng tranh chấp')
            """,disputeId,userId,stored.relativePath(),stored.mime());
        jdbc.update("UPDATE dbo.DONHANG SET TrangThaiTruocTranhChap=?,TrangThaiDonHang='DISPUTED',NgayCapNhat=SYSUTCDATETIME() WHERE MaDonHang=?",status,orderId);
        sns.notifyUser(other,"RESULT","Có tranh chấp đơn hàng","Đơn hàng "+orderId+" có tranh chấp mới.",
            "DISPUTE",disputeId,"#/orders/"+orderId,"DISPUTE-OPEN-"+disputeId);
        sns.notifyOrderDisputeAdmins(orderId,disputeId);
        return disputeId;
    }
    @Transactional
    public void resolve(long admin,long disputeId,String conclusion){
        access.role(admin,"ADMIN",false);
        if(conclusion==null||conclusion.trim().length()<50||conclusion.length()>4000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Conclusion must be at least 50 characters");
        var refs=jdbc.queryForList("SELECT MaDonHang FROM dbo.TRANHCHAP WHERE MaTranhChap=?",disputeId);
        if(refs.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Dispute not found");
        long orderId=id(refs.get(0),"MaDonHang");
        lock(orderId); // Consistent lock order: DONHANG before TRANHCHAP.
        var found=jdbc.queryForList("SELECT * FROM dbo.TRANHCHAP WITH(UPDLOCK,HOLDLOCK) WHERE MaTranhChap=?",disputeId);
        if(found.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Dispute not found");
        var row=found.get(0);
        if("CLOSED".equals(row.get("TrangThai"))||"RESOLVED".equals(row.get("TrangThai")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Already resolved");
        jdbc.update("""
            UPDATE dbo.TRANHCHAP SET TrangThai='RESOLVED',MaAdminXuLy=?,KetLuan=?,
                NgayCapNhat=SYSUTCDATETIME() WHERE MaTranhChap=?
            """,admin,conclusion,disputeId);
        // Remain DISPUTED until the financial outcome is reconciled separately.
        // Restoring DELIVERED here would incorrectly allow scheduled completion/payout.
        for(long receiver:new long[]{id(row,"MaNguoiMoTranhChap"),id(row,"MaBenLienQuan")})
            sns.notifyUser(receiver,"RESULT","Tranh chấp đã có kết luận",
                "Đã có kết luận cho đơn hàng "+orderId+"; đang chờ xử lý tài chính.","DISPUTE",disputeId,"#/orders/"+orderId,
                "DISPUTE-RESOLVED-"+disputeId+"-"+receiver);
    }
    @Transactional
    public void rating(long userId,long orderId,int score,String text){
        if(score<1||score>5||text!=null&&text.length()>500)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Rating must be 1-5");
        var o=lock(orderId);
        long buyer=id(o,"MaNguoiMua"),seller=id(o,"MaNguoiBan");
        if(userId!=buyer&&userId!=seller)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Order party only");
        if(!"COMPLETED".equals(o.get("TrangThaiDonHang")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Only completed orders can be rated");
        long target=userId==buyer?seller:buyer;
        jdbc.update("""
            INSERT INTO dbo.DANHGIAGIAODICH(MaDonHang,MaNguoiDanhGia,MaNguoiDuocDanhGia,DiemSo,BinhLuan)
            VALUES(?,?,?,?,?)
            """,orderId,userId,target,score,text);
        sns.notifyUser(target,"ORDER","Đơn hàng có đánh giá mới",
            "Đơn hàng "+orderId+" đã được đối tác đánh giá.","ORDER",orderId,
            "#/orders/"+orderId,"ORDER-RATING-"+orderId+"-"+userId);
    }

    /** Called by scheduled worker; must serialize with dispute/receive operations. */
    @Transactional
    public void completeDelivered(long orderId){
        Map<String,Object> o=lock(orderId);
        if(!"DELIVERED".equals(o.get("TrangThaiDonHang")) ||
                !"PAID".equals(o.get("TrangThaiThanhToan"))) return;
        int changed=jdbc.update("""
            UPDATE dbo.DONHANG SET TrangThaiDonHang='COMPLETED',NgayHoanTat=SYSUTCDATETIME(),
                NgayCapNhat=SYSUTCDATETIME()
            WHERE MaDonHang=? AND TrangThaiDonHang='DELIVERED'
              AND NgayNhanHang<=DATEADD(HOUR,-72,SYSUTCDATETIME())
              AND NOT EXISTS(SELECT 1 FROM dbo.TRANHCHAP
                   WHERE MaDonHang=? AND TrangThai NOT IN('RESOLVED','CLOSED'))
            """,orderId,orderId);
        if(changed==1){
            for(long receiver:new long[]{id(o,"MaNguoiMua"),id(o,"MaNguoiBan")})
                sns.notifyUser(receiver,"ORDER","Đơn hàng đã hoàn tất",
                    "Đơn hàng "+orderId+" đã hoàn tất quy trình nhận hàng; giải ngân cần đối soát riêng.",
                    "ORDER",orderId,"#/orders/"+orderId,"ORDER-COMPLETED-"+orderId+"-"+receiver);
        }
    }

    /** Notify overdue payment without forfeiting funds automatically. */
    @Transactional
    public void remindOverdue(long orderId){
        Map<String,Object> o=lock(orderId);
        if(!"UNPAID".equals(o.get("TrangThaiThanhToan"))) return;
        Long due=jdbc.queryForObject("""
            SELECT COUNT_BIG(*) FROM dbo.DONHANG WHERE MaDonHang=?
              AND HanThanhToan<SYSUTCDATETIME()
            """,Long.class,orderId);
        if(due==null||due==0 || o.get("NgayThongBaoQuaHan")!=null)return;
        for(long receiver:new long[]{id(o,"MaNguoiMua"),id(o,"MaNguoiBan")})
            sns.notifyUser(receiver,"PAYMENT","Đơn hàng quá hạn thanh toán",
                "Đơn hàng "+orderId+" đã quá hạn, vui lòng liên hệ quản trị viên để xử lý.",
                "ORDER",orderId,"#/orders/"+orderId,"ORDER-PAYMENT-OVERDUE-"+orderId+"-"+receiver);
        jdbc.update("UPDATE dbo.DONHANG SET NgayThongBaoQuaHan=SYSUTCDATETIME() WHERE MaDonHang=? AND NgayThongBaoQuaHan IS NULL",orderId);
    }

    public record Evidence(Resource resource,String mime){}
    @Transactional(readOnly=true)
    public Evidence loadEvidence(long userId,long orderId,long evidenceId,boolean dispute){
        access.orderParty(userId,orderId);
        List<Map<String,Object>> rows=dispute?jdbc.queryForList("""
            SELECT b.DuongDan,b.LoaiMIME
            FROM dbo.BANGCHUNGTRANHCHAP b JOIN dbo.TRANHCHAP d ON d.MaTranhChap=b.MaTranhChap
            WHERE d.MaDonHang=? AND b.MaBangChungTranhChap=?
            """,orderId,evidenceId):jdbc.queryForList("""
            SELECT b.DuongDan,b.LoaiMIME
            FROM dbo.BANGCHUNGVANCHUYEN b JOIN dbo.VANCHUYEN v ON v.MaVanChuyen=b.MaVanChuyen
            WHERE v.MaDonHang=? AND b.MaBangChung=?
            """,orderId,evidenceId);
        if(rows.size()!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Evidence not found");
        var row=rows.get(0);
        return new Evidence(evidenceStore.resource(String.valueOf(row.get("DuongDan"))),
            String.valueOf(row.get("LoaiMIME")));
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> adminDisputes(long adminId,int page,int size,String status){
        access.role(adminId,"ADMIN",false);
        int p=Math.max(0,page),s=Math.max(1,Math.min(100,size));
        String normalized=status==null?"":status.trim().toUpperCase();
        if(!normalized.isEmpty()&&!List.of("OPEN","VERIFYING","NEED_INFO","RESOLVED","CLOSED").contains(normalized))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid dispute status");
        return jdbc.queryForList("""
            SELECT d.MaTranhChap,d.MaDonHang,d.LoaiTranhChap,d.LyDo,d.TrangThai,
                   d.KetLuan,d.NgayTao,d.NgayCapNhat,d.MaNguoiMoTranhChap,d.MaBenLienQuan,
                   o.MaNguoiMua,o.MaNguoiBan,o.TrangThaiDonHang,o.TrangThaiThanhToan,o.GiaTrung,
                   t.TenTaiSan,
                   COALESCE(NULLIF(pb.HoTen,N''),NULLIF(bu.TenDangNhap,N''),N'Người mua') AS TenNguoiMua,
                   bu.Email AS EmailNguoiMua,bu.SoDienThoai AS SoDienThoaiNguoiMua,
                   COALESCE(NULLIF(ps.HoTen,N''),NULLIF(su.TenDangNhap,N''),N'Người bán') AS TenNguoiBan,
                   su.Email AS EmailNguoiBan,su.SoDienThoai AS SoDienThoaiNguoiBan,
                   (SELECT COUNT_BIG(*) FROM dbo.BANGCHUNGTRANHCHAP e
                    WHERE e.MaTranhChap=d.MaTranhChap) AS SoBangChung
            FROM dbo.TRANHCHAP d
            JOIN dbo.DONHANG o ON o.MaDonHang=d.MaDonHang
            JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=o.MaTaiSan
            JOIN dbo.NGUOIDUNG bu ON bu.MaNguoiDung=o.MaNguoiMua
            LEFT JOIN dbo.HOSONGUOIDUNG pb ON pb.MaNguoiDung=bu.MaNguoiDung
            JOIN dbo.NGUOIDUNG su ON su.MaNguoiDung=o.MaNguoiBan
            LEFT JOIN dbo.HOSONGUOIDUNG ps ON ps.MaNguoiDung=su.MaNguoiDung
            WHERE (?='' OR d.TrangThai=?)
            ORDER BY CASE WHEN d.TrangThai IN('OPEN','VERIFYING','NEED_INFO') THEN 0 ELSE 1 END,
                     d.MaTranhChap DESC
            OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,normalized,normalized,(long)p*s,s);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> myDisputes(long userId){
        return jdbc.queryForList("""
            SELECT t.MaTranhChap,t.MaDonHang,t.LoaiTranhChap,t.TrangThai,t.KetLuan,t.NgayTao
            FROM dbo.TRANHCHAP t WHERE t.MaNguoiMoTranhChap=? OR t.MaBenLienQuan=?
            ORDER BY t.MaTranhChap DESC
            """,userId,userId);
    }
}
