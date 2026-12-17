package com.huebid.backend.integrated.pay;

import com.huebid.backend.integrated.common.V2Access;
import com.huebid.backend.integrated.common.V2Money;
import com.huebid.backend.integrated.common.V2Keys;
import com.huebid.backend.integrated.sns.SnsService;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PayService {
    private final JdbcTemplate jdbc;
    private final V2Access guard;
    private final SnsService sns;
    private final Environment environment;
    private final SePayQrConfiguration qrConfiguration;
    public PayService(JdbcTemplate jdbc,V2Access guard,SnsService sns,Environment environment,
                      SePayQrConfiguration qrConfiguration){
        this.jdbc=jdbc;this.guard=guard;this.sns=sns;this.environment=environment;
        this.qrConfiguration=qrConfiguration;
    }
    public void requireDemoMoney(){
        String name=jdbc.queryForObject("SELECT DB_NAME()",String.class);
        boolean configured=Boolean.parseBoolean(environment.getProperty("HUEBID_DEMO_MONEY_ENABLED","false"));
        if(!environment.acceptsProfiles(Profiles.of("dev")) || !"HueBidDemo".equalsIgnoreCase(name) || !configured)
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Demo money is permitted only with dev + HueBidDemo + HUEBID_DEMO_MONEY_ENABLED=true");
    }
    private void ensureWallet(long userId){
        guard.participant(userId);
        jdbc.update("""
            INSERT INTO dbo.VIDIENTU(MaNguoiDung,SoDuKhaDung,SoDuBiKhoa,TrangThai)
            SELECT ?,0,0,'ACTIVE'
            WHERE NOT EXISTS(SELECT 1 FROM dbo.VIDIENTU WITH(UPDLOCK,HOLDLOCK) WHERE MaNguoiDung=?)
            """,userId,userId);
    }
    private Map<String,Object> lockWallet(long userId){
        ensureWallet(userId);
        return jdbc.queryForMap("""
            SELECT MaVi,SoDuKhaDung,SoDuBiKhoa,TrangThai
            FROM dbo.VIDIENTU WITH(UPDLOCK,HOLDLOCK) WHERE MaNguoiDung=?
            """,userId);
    }
    private BigDecimal money(Map<String,Object> row,String field){return (BigDecimal) row.get(field);}
    private long id(Map<String,Object> row,String field){return ((Number)row.get(field)).longValue();}
    private void updateWallet(long walletId,BigDecimal available,BigDecimal locked){
        if(available.signum()<0 || locked.signum()<0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Insufficient balance");
        int n=jdbc.update("""
            UPDATE dbo.VIDIENTU SET SoDuKhaDung=?,SoDuBiKhoa=?,NgayCapNhat=SYSUTCDATETIME()
            WHERE MaVi=? AND TrangThai='ACTIVE'
            """,available,locked,walletId);
        if(n!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"Wallet unavailable");
    }
    private void ledger(long walletId,Long transferId,Long depositId,Long orderId,String type,BigDecimal amount,
                        BigDecimal beforeAvailable,BigDecimal afterAvailable,
                        BigDecimal beforeLocked,BigDecimal afterLocked,String note){
        jdbc.update("""
            INSERT INTO dbo.SOGIAODICHVI (MaVi,MaGiaoDichThanhToan,MaKhoanKhoa,MaDonHang,
                LoaiGiaoDich,SoTien,SoDuKhaDungTruoc,SoDuKhaDungSau,
                SoDuKhoaTruoc,SoDuKhoaSau,NoiDung)
            VALUES(?,?,?,?,?,?,?,?,?,?,?)
            """,walletId,transferId,depositId,orderId,type,amount,
            beforeAvailable,afterAvailable,beforeLocked,afterLocked,note);
    }
    private boolean adminTestCreditConfigured(String database) {
        boolean enabled = Boolean.parseBoolean(
                environment.getProperty("HUEBID_ADMIN_TEST_CREDIT_ENABLED", "false"));
        String allowedDatabases = environment.getProperty(
                "HUEBID_ADMIN_TEST_CREDIT_DATABASES", "HueBidDemo");
        boolean databaseAllowed = Arrays.stream(allowedDatabases.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .anyMatch(value -> value.equalsIgnoreCase(database));
        return environment.acceptsProfiles(Profiles.of("dev")) && enabled && databaseAllowed;
    }

    private void requireAdminTestCredit(long adminId) {
        String database = jdbc.queryForObject("SELECT DB_NAME()", String.class);
        if (!adminTestCreditConfigured(database)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Admin test credit is disabled. Enable it only for the dev profile and an allow-listed test database.");
        }
        if (!guard.isActiveAdmin(adminId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only an ACTIVE ADMIN account may credit a test wallet.");
        }
    }

    @Transactional(readOnly=true)
    public Map<String,Object> capabilities(long userId){
        String database = jdbc.queryForObject("SELECT DB_NAME()", String.class);
        boolean demoEnabled = environment.acceptsProfiles(Profiles.of("dev"))
                && "HueBidDemo".equalsIgnoreCase(database)
                && Boolean.parseBoolean(environment.getProperty("HUEBID_DEMO_MONEY_ENABLED", "false"));
        boolean qrEnabled = qrConfiguration.isEnabledFor(database);
        boolean adminTestCreditEnabled = adminTestCreditConfigured(database)
                && guard.isActiveAdmin(userId);
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("database", database);
        result.put("demoCreditEnabled", demoEnabled);
        result.put("adminTestCreditEnabled", adminTestCreditEnabled);
        result.put("realPaymentGatewayEnabled", qrEnabled);
        result.put("qrTransferEnabled", qrEnabled);
        result.put("provider", qrEnabled ? "SEPAY_QR" : null);
        result.put("bankCode", qrEnabled ? qrConfiguration.bankCode() : null);
        result.put("accountNumber", qrEnabled ? qrConfiguration.accountNumber() : null);
        result.put("accountName", qrEnabled ? qrConfiguration.accountName() : null);
        result.put("expiryMinutes", qrEnabled ? qrConfiguration.expiryMinutes() : null);
        result.put("supportedProviders", qrEnabled ? List.of("SEPAY_QR") : List.of());
        return result;
    }

    @Transactional
    public Map<String,Object> wallet(long userId){
        ensureWallet(userId);
        return jdbc.queryForMap("""
            SELECT MaVi,MaNguoiDung,SoDuKhaDung,SoDuBiKhoa,TrangThai
            FROM dbo.VIDIENTU WHERE MaNguoiDung=?
            """,userId);
    }
    @Transactional(readOnly=true)
    public List<Map<String,Object>> history(long userId,int page,int size){
        int p=Math.max(0,page),s=Math.max(1,Math.min(100,size));
        return jdbc.queryForList("""
            SELECT l.MaSoGiaoDich,l.LoaiGiaoDich,l.SoTien,l.SoDuKhaDungTruoc,
                l.SoDuKhaDungSau,l.SoDuKhoaTruoc,l.SoDuKhoaSau,l.NoiDung,l.NgayTao
            FROM dbo.SOGIAODICHVI l JOIN dbo.VIDIENTU v ON v.MaVi=l.MaVi
            WHERE v.MaNguoiDung=? ORDER BY l.MaSoGiaoDich DESC
            OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,userId,(long)p*s,s);
    }
    @Transactional
    public Map<String,Object> requestTopUp(long userId,BigDecimal amount,String idem){
        String database = jdbc.queryForObject("SELECT DB_NAME()", String.class);
        if (!qrConfiguration.isEnabledFor(database)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "SePay QR is not configured for the HueBid database");
        }
        guard.role(userId,"BIDDER",true);
        BigDecimal sum=V2Money.positive(amount);
        String key=validateKey(idem);
        Map<String,Object> wallet=lockWallet(userId);
        long walletId=id(wallet,"MaVi");
        jdbc.update("""
            UPDATE dbo.GIAODICHTHANHTOAN
            SET TrangThai='EXPIRED',NgayCapNhat=SYSUTCDATETIME(),
                GhiChu=N'QR payment expired before verified transfer'
            WHERE MaVi=? AND LoaiGiaoDich='TOPUP' AND PhuongThucTT='QR'
              AND TrangThai='PENDING' AND NgayHetHan<=SYSUTCDATETIME()
            """,walletId);

        List<Map<String,Object>> old=jdbc.queryForList("""
            SELECT MaGiaoDichThanhToan,TrangThai,SoTien,MaVi,LoaiGiaoDich,
                   PhuongThucTT,MaNoiDungChuyenKhoan,NgayHetHan
            FROM dbo.GIAODICHTHANHTOAN WITH (UPDLOCK,HOLDLOCK)
            WHERE KhoaChongTrung=?
            """,key);
        if(!old.isEmpty() && (old.get(0).get("MaVi")==null
                || id(old.get(0),"MaVi")!=walletId
                || !"TOPUP".equals(old.get(0).get("LoaiGiaoDich"))
                || !"QR".equals(old.get(0).get("PhuongThucTT")))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Idempotency key belongs to another request");
        }
        if(!old.isEmpty()) {
            if(((BigDecimal)old.get(0).get("SoTien")).compareTo(sum)!=0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Idempotency key reused with different amount");
            }
            if(old.get(0).get("MaNoiDungChuyenKhoan")==null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This idempotency key belongs to a legacy top-up; create a new request");
            }
            return topUpResponse(old.get(0));
        }

        List<Map<String,Object>> activeTopUps=jdbc.queryForList("""
            SELECT TOP (1) MaGiaoDichThanhToan,TrangThai,SoTien,MaVi,LoaiGiaoDich,
                   PhuongThucTT,MaNoiDungChuyenKhoan,NgayHetHan
            FROM dbo.GIAODICHTHANHTOAN WITH (UPDLOCK,HOLDLOCK)
            WHERE MaVi=? AND LoaiGiaoDich='TOPUP' AND PhuongThucTT='QR'
              AND TrangThai IN ('PENDING','REVIEW')
            ORDER BY CASE WHEN TrangThai='REVIEW' THEN 0 ELSE 1 END,
                     MaGiaoDichThanhToan DESC
            """,walletId);
        if(!activeTopUps.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already have an active QR top-up. Complete it or contact support for reconciliation.");
        }

        String paymentCode=qrConfiguration.newPaymentCode();
        LocalDateTime expiresAt=LocalDateTime.now(ZoneOffset.UTC)
                .plus(qrConfiguration.expiryMinutes(), ChronoUnit.MINUTES);
        long tx=V2Keys.insert(jdbc,"""
            INSERT INTO dbo.GIAODICHTHANHTOAN
                (MaVi,SoTien,LoaiGiaoDich,TrangThai,PhuongThucTT,
                 KhoaChongTrung,GhiChu,MaNoiDungChuyenKhoan,NgayHetHan)
            VALUES(?,?,'TOPUP','PENDING','QR',?,?,
                   ?,?)
            """,ps->{V2Keys.parameter(ps,1,walletId);V2Keys.parameter(ps,2,sum);
                V2Keys.parameter(ps,3,key);
                V2Keys.parameter(ps,4,"Awaiting verified SePay bank-transfer webhook");
                V2Keys.parameter(ps,5,paymentCode);V2Keys.parameter(ps,6,expiresAt);});
        Map<String,Object> created=jdbc.queryForMap("""
            SELECT MaGiaoDichThanhToan,TrangThai,SoTien,MaVi,LoaiGiaoDich,
                   PhuongThucTT,MaNoiDungChuyenKhoan,NgayHetHan
            FROM dbo.GIAODICHTHANHTOAN WHERE MaGiaoDichThanhToan=?
            """,tx);
        return topUpResponse(created);
    }

    @Transactional
    public Map<String,Object> currentTopUp(long userId) {
        Map<String,Object> wallet=lockWallet(userId);
        long walletId=id(wallet,"MaVi");
        jdbc.update("""
            UPDATE dbo.GIAODICHTHANHTOAN
            SET TrangThai='EXPIRED',NgayCapNhat=SYSUTCDATETIME(),
                GhiChu=N'QR payment expired before verified transfer'
            WHERE MaVi=? AND LoaiGiaoDich='TOPUP' AND PhuongThucTT='QR'
              AND TrangThai='PENDING' AND NgayHetHan<=SYSUTCDATETIME()
            """,walletId);
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT TOP (1) MaGiaoDichThanhToan,TrangThai,SoTien,MaVi,LoaiGiaoDich,
                   PhuongThucTT,MaNoiDungChuyenKhoan,NgayHetHan
            FROM dbo.GIAODICHTHANHTOAN
            WHERE MaVi=? AND LoaiGiaoDich='TOPUP' AND PhuongThucTT='QR'
              AND TrangThai IN ('PENDING','REVIEW')
            ORDER BY CASE WHEN TrangThai='REVIEW' THEN 0 ELSE 1 END,
                     MaGiaoDichThanhToan DESC
            """,walletId);
        return rows.isEmpty()?null:topUpResponse(rows.get(0));
    }

    @Transactional
    public Map<String,Object> topUpStatus(long userId,long transactionId) {
        jdbc.update("""
            UPDATE g
            SET g.TrangThai='EXPIRED',g.NgayCapNhat=SYSUTCDATETIME(),
                g.GhiChu=N'QR payment expired before verified transfer'
            FROM dbo.GIAODICHTHANHTOAN g
            JOIN dbo.VIDIENTU v ON v.MaVi=g.MaVi
            WHERE g.MaGiaoDichThanhToan=? AND v.MaNguoiDung=?
              AND g.LoaiGiaoDich='TOPUP' AND g.PhuongThucTT='QR'
              AND g.TrangThai='PENDING' AND g.NgayHetHan<=SYSUTCDATETIME()
            """,transactionId,userId);
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT TOP (1) g.MaGiaoDichThanhToan,g.TrangThai,g.SoTien,g.MaVi,
                   g.LoaiGiaoDich,g.PhuongThucTT,g.MaNoiDungChuyenKhoan,g.NgayHetHan
            FROM dbo.GIAODICHTHANHTOAN g
            JOIN dbo.VIDIENTU v ON v.MaVi=g.MaVi
            WHERE g.MaGiaoDichThanhToan=? AND v.MaNguoiDung=?
              AND g.LoaiGiaoDich='TOPUP' AND g.PhuongThucTT='QR'
            """,transactionId,userId);
        if(rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Top-up not found");
        }
        return topUpResponse(rows.get(0));
    }

    private Map<String,Object> topUpResponse(Map<String,Object> row) {
        Map<String,Object> result=new LinkedHashMap<>();
        long amount=((BigDecimal)row.get("SoTien")).longValueExact();
        String code=String.valueOf(row.get("MaNoiDungChuyenKhoan"));
        String status=String.valueOf(row.get("TrangThai"));
        result.put("maGiaoDichThanhToan",id(row,"MaGiaoDichThanhToan"));
        result.put("trangThai",status);
        result.put("soTien",amount);
        result.put("maNoiDungChuyenKhoan",code);
        result.put("nganHang",qrConfiguration.bankCode());
        result.put("soTaiKhoan",qrConfiguration.accountNumber());
        result.put("chuTaiKhoan",qrConfiguration.accountName());
        result.put("qrImageUrl","PENDING".equalsIgnoreCase(status)
                ?qrConfiguration.qrImageUrl(amount,code):null);
        Object expiry=row.get("NgayHetHan");
        String expiryText=null;
        if(expiry instanceof Timestamp timestamp) expiryText=timestamp.toLocalDateTime().toInstant(ZoneOffset.UTC).toString();
        else if(expiry instanceof LocalDateTime dateTime) expiryText=dateTime.toInstant(ZoneOffset.UTC).toString();
        else if(expiry!=null) expiryText=expiry.toString();
        result.put("ngayHetHan",expiryText);
        result.put("expiryMinutes",qrConfiguration.expiryMinutes());
        result.put("phuongThucTT","QR");
        return result;
    }

    private String validateKey(String key){
        if(key==null||!key.matches("[A-Za-z0-9._:-]{8,100}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Idempotency-Key must be 8-100 safe chars");
        return key;
    }
    @Transactional
    public Map<String,Object> demoCredit(long userId,BigDecimal amount,String idem){
        requireDemoMoney();
        guard.role(userId,"ADMIN",false);
        BigDecimal sum=V2Money.positive(amount);String key=validateKey(idem);
        Map<String,Object> row=lockWallet(userId);long walletId=id(row,"MaVi");
        List<Map<String,Object>> existing=jdbc.queryForList("""
            SELECT MaGiaoDichThanhToan,TrangThai,SoTien,MaVi,LoaiGiaoDich FROM dbo.GIAODICHTHANHTOAN
            WHERE KhoaChongTrung=?
            """,key);
        if(!existing.isEmpty() && (existing.get(0).get("MaVi")==null || id(existing.get(0),"MaVi")!=walletId
                || !"TOPUP".equals(existing.get(0).get("LoaiGiaoDich"))))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Idempotency key belongs to another request");
        if(!existing.isEmpty()){
            if(((BigDecimal)existing.get(0).get("SoTien")).compareTo(sum)!=0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Idempotency collision");
            return existing.get(0);
        }
        BigDecimal av=money(row,"SoDuKhaDung"),locked=money(row,"SoDuBiKhoa");
        long tx=V2Keys.insert(jdbc,"""
            INSERT INTO dbo.GIAODICHTHANHTOAN (MaVi,SoTien,LoaiGiaoDich,TrangThai,
                PhuongThucTT,KhoaChongTrung,GhiChu) VALUES(?,?,'TOPUP','SUCCESS','INTERNAL',?,?)
            """,ps->{V2Keys.parameter(ps,1,walletId);V2Keys.parameter(ps,2,sum);
                V2Keys.parameter(ps,3,key);V2Keys.parameter(ps,4,"DEMO ONLY: synthetic credit");});
        BigDecimal after=av.add(sum);updateWallet(walletId,after,locked);
        ledger(walletId,tx,null,null,"TOPUP",sum,av,after,locked,locked,"DEMO ONLY");
        return Map.of("maGiaoDichThanhToan",tx,"trangThai","SUCCESS","soTien",sum,"demoOnly",true);
    }
    /**
     * Adds test-only wallet funds to an ACTIVE user's wallet.
     * It is restricted to an ACTIVE ADMIN, the dev profile and an explicit database allow-list.
     * Payment row, wallet balance and ledger entry are committed atomically.
     */
    @Transactional
    public Map<String,Object> adminCredit(long adminId,Long targetUserId,BigDecimal amount,
                                          String idem,String note){
        requireAdminTestCredit(adminId);
        if(targetUserId==null||targetUserId<1)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid target user id");
        BigDecimal sum=V2Money.positive(amount);
        String key=validateKey(idem);
        String reason=note==null||note.isBlank()?"Nạp số dư thử nghiệm":note.trim();
        if(reason.length()>300)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Credit note must not exceed 300 characters");
        String auditNote="ADMIN_TEST_CREDIT | Admin #"+adminId+" | "+reason;

        // Lock the unique idempotency key first, so a retry cannot mint a second credit.
        List<Map<String,Object>> existing=jdbc.queryForList("""
            SELECT p.MaGiaoDichThanhToan,p.TrangThai,p.SoTien,p.MaVi,
                   p.LoaiGiaoDich,p.PhuongThucTT,p.GhiChu,v.MaNguoiDung
            FROM dbo.GIAODICHTHANHTOAN p WITH (UPDLOCK,HOLDLOCK)
            LEFT JOIN dbo.VIDIENTU v ON v.MaVi=p.MaVi
            WHERE p.KhoaChongTrung=?
            """,key);
        if(!existing.isEmpty()){
            Map<String,Object> old=existing.get(0);
            boolean sameTarget=old.get("MaNguoiDung")!=null
                    && id(old,"MaNguoiDung")==targetUserId;
            boolean sameKind="TOPUP".equals(old.get("LoaiGiaoDich"))
                    && "INTERNAL".equals(old.get("PhuongThucTT"))
                    && String.valueOf(old.get("GhiChu")).startsWith("ADMIN_TEST_CREDIT |");
            if(!sameTarget||!sameKind)
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Idempotency key belongs to another transaction");
            if(((BigDecimal)old.get("SoTien")).compareTo(sum)!=0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Idempotency key reused with a different amount");
            return Map.of("maGiaoDichThanhToan",id(old,"MaGiaoDichThanhToan"),
                    "maNguoiDung",targetUserId,"soTien",sum,"trangThai",
                    String.valueOf(old.get("TrangThai")),"demoOnly",true,"replayed",true);
        }

        Map<String,Object> wallet=lockWallet(targetUserId);
        long walletId=id(wallet,"MaVi");
        BigDecimal beforeAvailable=money(wallet,"SoDuKhaDung");
        BigDecimal locked=money(wallet,"SoDuBiKhoa");
        long tx=V2Keys.insert(jdbc,"""
            INSERT INTO dbo.GIAODICHTHANHTOAN
                (MaVi,SoTien,LoaiGiaoDich,TrangThai,PhuongThucTT,KhoaChongTrung,GhiChu)
            VALUES(?,?,'TOPUP','SUCCESS','INTERNAL',?,?)
            """,ps->{V2Keys.parameter(ps,1,walletId);V2Keys.parameter(ps,2,sum);
                V2Keys.parameter(ps,3,key);V2Keys.parameter(ps,4,auditNote);});
        BigDecimal afterAvailable=beforeAvailable.add(sum);
        updateWallet(walletId,afterAvailable,locked);
        ledger(walletId,tx,null,null,"TOPUP",sum,beforeAvailable,afterAvailable,
                locked,locked,auditNote);
        return Map.of("maGiaoDichThanhToan",tx,"maNguoiDung",targetUserId,
                "soTien",sum,"trangThai","SUCCESS","demoOnly",true,"replayed",false);
    }

    /**
     * Returns active accounts that an authorized administrator may select as a test-credit recipient.
     * The same environment/database/ACTIVE-ADMIN restrictions as the credit operation apply.
     */
    @Transactional(readOnly=true)
    public List<Map<String,Object>> adminCreditTargets(long adminId,String keyword){
        requireAdminTestCredit(adminId);
        String q=keyword==null?"":keyword.trim();
        if(q.length()>100) q=q.substring(0,100);
        return jdbc.queryForList("""
            SELECT TOP (500)
                u.MaNguoiDung,
                u.TenDangNhap,
                u.Email,
                u.TrangThaiTaiKhoan
            FROM dbo.NGUOIDUNG u
            WHERE u.TrangThaiTaiKhoan='ACTIVE'
              AND (?='' OR CHARINDEX(?,CONVERT(varchar(30),u.MaNguoiDung))>0
                   OR CHARINDEX(?,ISNULL(u.TenDangNhap,N''))>0
                   OR CHARINDEX(?,ISNULL(u.Email,''))>0)
            ORDER BY CASE WHEN u.MaNguoiDung=? THEN 0 ELSE 1 END,
                     u.MaNguoiDung DESC
            """,q,q,q,q,adminId);
    }

    /** Called inside AUC registration transaction. */
    public long hold(long userId,long sessionId,BigDecimal amount){
        BigDecimal sum=V2Money.positive(amount);
        Map<String,Object> wallet=lockWallet(userId);long walletId=id(wallet,"MaVi");
        List<Map<String,Object>> present=jdbc.queryForList("""
            SELECT MaKhoanKhoa,TrangThai FROM dbo.KHOANKHOATIENCOC
            WHERE MaVi=? AND MaPhien=?
            """,walletId,sessionId);
        if(!present.isEmpty()) {
            if(!"ACTIVE".equals(present.get(0).get("TrangThai")))
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Deposit already closed");
            return id(present.get(0),"MaKhoanKhoa");
        }
        BigDecimal av=money(wallet,"SoDuKhaDung"),locked=money(wallet,"SoDuBiKhoa");
        if(av.compareTo(sum)<0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Insufficient wallet balance for deposit");
        long holdId=V2Keys.insert(jdbc,"""
            INSERT INTO dbo.KHOANKHOATIENCOC(MaVi,MaPhien,TyLeCoc,SoTienDatCoc,TrangThai)
            VALUES(?,?,0,?,'ACTIVE')
            """,ps->{V2Keys.parameter(ps,1,walletId);V2Keys.parameter(ps,2,sessionId);V2Keys.parameter(ps,3,sum);});
        updateWallet(walletId,av.subtract(sum),locked.add(sum));
        ledger(walletId,null,holdId,null,"DEPOSIT_HOLD",sum,av,av.subtract(sum),locked,locked.add(sum),"Auction deposit hold");
        return holdId;
    }
    public void releaseUnwonDeposits(long sessionId,Long winnerId){
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT h.MaKhoanKhoa,v.MaNguoiDung FROM dbo.KHOANKHOATIENCOC h
            JOIN dbo.VIDIENTU v ON v.MaVi=h.MaVi
            WHERE h.MaPhien=? AND h.TrangThai='ACTIVE'
            """,sessionId);
        for(Map<String,Object> row:rows){
            long userId=id(row,"MaNguoiDung");
            if(winnerId!=null && winnerId==userId)continue;
            releaseHold(id(row,"MaKhoanKhoa"));
        }
    }
    private void releaseHold(long holdId){
        Map<String,Object> hold=jdbc.queryForMap("""
            SELECT h.MaKhoanKhoa,h.SoTienDatCoc,h.TrangThai,v.MaNguoiDung
            FROM dbo.KHOANKHOATIENCOC h JOIN dbo.VIDIENTU v ON v.MaVi=h.MaVi
            WHERE h.MaKhoanKhoa=?
            """,holdId);
        if(!"ACTIVE".equals(hold.get("TrangThai")))return;
        long owner=id(hold,"MaNguoiDung");Map<String,Object> wallet=lockWallet(owner);
        BigDecimal sum=money(hold,"SoTienDatCoc");BigDecimal av=money(wallet,"SoDuKhaDung"),locked=money(wallet,"SoDuBiKhoa");
        if(locked.compareTo(sum)<0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Locked balance mismatch");
        int n=jdbc.update("""
            UPDATE dbo.KHOANKHOATIENCOC SET TrangThai='RELEASED',NgayGiaiPhong=SYSUTCDATETIME()
            WHERE MaKhoanKhoa=? AND TrangThai='ACTIVE'
            """,holdId);
        if(n!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Deposit changed concurrently");
        updateWallet(id(wallet,"MaVi"),av.add(sum),locked.subtract(sum));
        ledger(id(wallet,"MaVi"),null,holdId,null,"DEPOSIT_RELEASE",sum,
            av,av.add(sum),locked,locked.subtract(sum),"Release after auction end");
    }
    /** Demo-only payment endpoint retained for existing test scripts. */
    @Transactional
    public Map<String,Object> payDemoOrder(long userId,long orderId,String idem){
        requireDemoMoney();
        return payOrderWithVerifiedWallet(userId,orderId,idem,true);
    }

    /** PAY-UC05: real wallet settlement using ONLY the wallet's recorded available balance.
     * No balance is created here; all external top-ups require a verified IPN.
     */
    @Transactional
    public Map<String,Object> payWalletOrder(long userId,long orderId,String idem){
        return payOrderWithVerifiedWallet(userId,orderId,idem,false);
    }

    private Map<String,Object> payOrderWithVerifiedWallet(long userId,long orderId,String idem,boolean demo){
        guard.role(userId,"BIDDER",true);String key=validateKey(idem);
        var orders=jdbc.queryForList("""
            SELECT * FROM dbo.DONHANG WITH(UPDLOCK,HOLDLOCK)
            WHERE MaDonHang=?
            """,orderId);
        if(orders.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Order not found");
        Map<String,Object> order=orders.get(0);
        if(id(order,"MaNguoiMua")!=userId)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Winning buyer only");
        var prior=jdbc.queryForList("""
            SELECT MaGiaoDichThanhToan,MaDonHang,SoTien,TrangThai FROM dbo.GIAODICHTHANHTOAN
            WHERE KhoaChongTrung=? AND LoaiGiaoDich='ORDER_PAYMENT'
            """,key);
        if(!prior.isEmpty()) {
            var first=prior.get(0);
            if(id(first,"MaDonHang")!=orderId ||
                    ((BigDecimal) first.get("SoTien")).compareTo(money(order,"GiaTrung"))!=0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Payment idempotency mismatch");
            return Map.of("maDonHang",orderId,"maGiaoDichThanhToan",id(first,"MaGiaoDichThanhToan"),
                    "trangThaiThanhToan",String.valueOf(first.get("TrangThai")),"demoOnly",demo,"replayed",true);
        }
        if(!"UNPAID".equals(order.get("TrangThaiThanhToan")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Order already paid/processing");
        Object deadlineObject=order.get("HanThanhToan");
        LocalDateTime deadline=deadlineObject instanceof Timestamp ts?ts.toLocalDateTime():
                deadlineObject instanceof LocalDateTime dt?dt:null;
        if(deadline!=null && !LocalDateTime.now(ZoneOffset.UTC).isBefore(deadline)){
            boolean demoDeadlineRenewal=environment.acceptsProfiles(Profiles.of("dev"))
                && Boolean.parseBoolean(environment.getProperty(
                    "huebid.orders.demo-payment-deadline-renewal-enabled","false"));
            if(!demoDeadlineRenewal)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Payment deadline expired");

            // Local demo only: renew this unpaid order's deadline for 24 hours.
            // The buyer, order status, wallet balance, deposit hold and payment checks
            // below are still enforced exactly as in the normal payment flow.
            int renewed=jdbc.update("""
                UPDATE dbo.DONHANG
                SET HanThanhToan=DATEADD(HOUR,24,SYSUTCDATETIME()),
                    NgayCapNhat=SYSUTCDATETIME()
                WHERE MaDonHang=? AND MaNguoiMua=?
                  AND TrangThaiThanhToan='UNPAID'
                """,orderId,userId);
            if(renewed!=1)
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Unable to renew payment deadline for this demo order");
        }
        Map<String,Object> wallet=lockWallet(userId);
        long walletId=id(wallet,"MaVi");
        BigDecimal due=money(order,"SoTienConLai"),deposit=money(order,"TienCoc");
        BigDecimal av=money(wallet,"SoDuKhaDung"),locked=money(wallet,"SoDuBiKhoa");
        if(av.compareTo(due)<0||locked.compareTo(deposit)<0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Insufficient wallet funds");
        Long holdId=order.get("MaKhoanCoc")==null?null:id(order,"MaKhoanCoc");
        if(holdId!=null){
            int h=jdbc.update("""
                UPDATE dbo.KHOANKHOATIENCOC SET TrangThai='APPLIED_TO_ORDER',NgayGiaiPhong=SYSUTCDATETIME()
                WHERE MaKhoanKhoa=? AND TrangThai='ACTIVE' AND SoTienDatCoc=?
                """,holdId,deposit);
            if(h!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Winning deposit is not active");
        } else if(deposit.signum()>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Missing deposit");
        long tx=V2Keys.insert(jdbc,"""
            INSERT INTO dbo.GIAODICHTHANHTOAN(MaVi,MaDonHang,MaKhoanKhoa,SoTien,
                LoaiGiaoDich,TrangThai,PhuongThucTT,KhoaChongTrung,GhiChu)
            VALUES(?,?,?,?, 'ORDER_PAYMENT','SUCCESS','INTERNAL',?,?)
            """,ps->{V2Keys.parameter(ps,1,walletId);V2Keys.parameter(ps,2,orderId);
                V2Keys.parameter(ps,3,holdId);V2Keys.parameter(ps,4,money(order,"GiaTrung"));
                V2Keys.parameter(ps,5,key);V2Keys.parameter(ps,6,demo?"DEMO wallet settlement":"Verified wallet settlement");});
        BigDecimal afterAvail=av.subtract(due),afterLocked=locked.subtract(deposit);
        updateWallet(walletId,afterAvail,afterLocked);
        ledger(walletId,tx,holdId,orderId,"ORDER_PAYMENT",money(order,"GiaTrung"),
            av,afterAvail,locked,afterLocked,demo?"DEMO order payment":"Wallet order payment");
        jdbc.update("""
            UPDATE dbo.DONHANG SET TrangThaiThanhToan='PAID',TrangThaiDonHang='CONFIRMED',
                NgayCapNhat=SYSUTCDATETIME() WHERE MaDonHang=? AND TrangThaiThanhToan='UNPAID'
            """,orderId);
        sns.notifyUser(userId,"PAYMENT","Thanh toán đơn hàng thành công",
            "Đơn hàng "+orderId+" đã ghi nhận thanh toán bằng ví.","ORDER",orderId,
            "#/orders/"+orderId,"ORDER-PAID-BUYER-"+orderId);
        sns.notifyUser(id(order,"MaNguoiBan"),"PAYMENT","Đơn hàng đã thanh toán",
            "Đơn hàng "+orderId+" đã thanh toán bằng ví HueBid.","ORDER",orderId,
            "#/orders/"+orderId,"ORDER-PAID-"+orderId);
        return Map.of("maDonHang",orderId,"maGiaoDichThanhToan",tx,"trangThaiThanhToan","PAID","demoOnly",demo);
    }
}
