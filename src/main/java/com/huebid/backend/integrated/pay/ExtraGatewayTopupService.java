package com.huebid.backend.integrated.pay;

import com.huebid.backend.integrated.common.V2Access;
import com.huebid.backend.integrated.common.V2Keys;
import com.huebid.backend.integrated.common.V2Money;
import com.huebid.backend.integrated.sns.SnsService;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * PAY-UC01: gateway-initiated wallet top-ups. The redirect URL is NEVER proof of
 * payment. Only a signed server-to-server IPN may atomically credit the wallet.
 * Sandbox gateways are restricted to HueBidDemo, live gateways to HueBid.
 */
@Service
public class ExtraGatewayTopupService {
    private static final DateTimeFormatter VNP_TIME=DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private final JdbcTemplate jdbc;
    private final V2Access access;
    private final ExtraGatewayConfiguration cfg;
    private final SnsService sns;
    private final ObjectMapper mapper;
    private final TransactionTemplate transaction;

    public ExtraGatewayTopupService(JdbcTemplate jdbc, V2Access access, ExtraGatewayConfiguration cfg,
                                    SnsService sns, ObjectMapper mapper, PlatformTransactionManager manager) {
        this.jdbc=jdbc; this.access=access; this.cfg=cfg; this.sns=sns; this.mapper=mapper;
        this.transaction=new TransactionTemplate(manager);
    }

    public Map<String,Boolean> capabilities() {
        String db=database();
        return Map.of("vnpayEnabled",cfg.ready("VNPAY",db),"momoEnabled",cfg.ready("MOMO",db));
    }
    private String database() { return jdbc.queryForObject("SELECT DB_NAME()",String.class); }
    private static String method(String value) {
        String v=value==null?"":value.trim().toUpperCase(java.util.Locale.ROOT);
        if (!v.equals("VNPAY")&&!v.equals("MOMO")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Chọn VNPay hoặc MoMo");
        return v;
    }
    private void enabled(String provider) {
        if(!cfg.ready(provider,database())) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Cổng "+provider+" chưa cấu hình đúng tài khoản đối tác và môi trường.");
    }

    public Map<String,Object> start(long userId, String selected, BigDecimal amount, String key, String sourceIp) {
        String provider=method(selected);
        enabled(provider);
        access.role(userId,"BIDDER",true);
        BigDecimal money=V2Money.positive(amount);
        // VNPay supports at most 12 digits after x100, MoMo also has a provider limit.
        if(money.compareTo(BigDecimal.valueOf(1_000_000_000L))>0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Số tiền vượt giới hạn cổng thanh toán.");
        if(key==null||!key.matches("[a-zA-Z0-9._:-]{8,100}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Idempotency-Key không hợp lệ.");

        // Commit the pending transaction BEFORE contacting MoMo or returning the VNPay redirect.
        Map<String,Object> row=transaction.execute(status -> createPending(userId,provider,money,key));
        if(row==null)throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"Không tạo được giao dịch.");
        String state=String.valueOf(row.get("TrangThai"));
        if(!"PENDING".equals(state))return sanitized(row,null);
        // Replaying an idempotency key must NEVER create a second MoMo checkout.
        if(provider.equals("MOMO") && !Boolean.TRUE.equals(row.get("_created")))
            return sanitized(row,null);
        String checkout=provider.equals("VNPAY") ? vnpayUrl(row,sourceIp) : momoUrl(row);
        return sanitized(row,checkout);
    }

    private Map<String,Object> createPending(long userId,String provider,BigDecimal amount,String key) {
        jdbc.update("""
            INSERT INTO dbo.VIDIENTU(MaNguoiDung,SoDuKhaDung,SoDuBiKhoa,TrangThai)
            SELECT ?,0,0,'ACTIVE' WHERE NOT EXISTS(
              SELECT 1 FROM dbo.VIDIENTU WITH(UPDLOCK,HOLDLOCK) WHERE MaNguoiDung=?)
            """, userId,userId);
        // Expire only genuinely unconfirmed checkout requests. Late paid IPNs
        // must be handled as REVIEW by the gateway callback, never double credited.
        jdbc.update("""
            UPDATE dbo.GIAODICHTHANHTOAN SET TrangThai='EXPIRED',NgayCapNhat=SYSUTCDATETIME()
            WHERE MaVi=(SELECT MaVi FROM dbo.VIDIENTU WHERE MaNguoiDung=?)
              AND LoaiGiaoDich='TOPUP' AND PhuongThucTT IN('VNPAY','MOMO')
              AND TrangThai='PENDING' AND NgayHetHan<=SYSUTCDATETIME()
            """,userId);
        Map<String,Object> wallet=jdbc.queryForMap("""
            SELECT MaVi,TrangThai FROM dbo.VIDIENTU WITH(UPDLOCK,HOLDLOCK) WHERE MaNguoiDung=?
            """, userId);
        if(!"ACTIVE".equals(wallet.get("TrangThai")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Ví đã bị khóa.");
        long walletId=number(wallet,"MaVi");
        List<Map<String,Object>> prior=jdbc.queryForList("""
            SELECT MaGiaoDichThanhToan,MaVi,SoTien,TrangThai,PhuongThucTT,MaGiaoDichCong,NgayHetHan
            FROM dbo.GIAODICHTHANHTOAN WITH(UPDLOCK,HOLDLOCK) WHERE KhoaChongTrung=?
            """,key);
        if(!prior.isEmpty()){
            Map<String,Object> old=prior.get(0);
            if(old.get("MaVi")==null||number(old,"MaVi")!=walletId || !provider.equals(old.get("PhuongThucTT"))
                || ((BigDecimal)old.get("SoTien")).compareTo(amount)!=0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Idempotency-Key đã được sử dụng cho yêu cầu khác.");
            old.put("_created",Boolean.FALSE);
            return old;
        }
        // One pending gateway payment per wallet avoids mixing multiple pending checkout attempts.
        Long active=jdbc.queryForObject("""
            SELECT COUNT_BIG(*) FROM dbo.GIAODICHTHANHTOAN WITH(UPDLOCK,HOLDLOCK)
            WHERE MaVi=? AND LoaiGiaoDich='TOPUP' AND PhuongThucTT IN('VNPAY','MOMO')
              AND TrangThai IN('PENDING','REVIEW')
            """,Long.class,walletId);
        if(active!=null&&active>0)throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Bạn đang có yêu cầu VNPay/MoMo chờ xử lý. Vui lòng kiểm tra trạng thái trước khi nạp lại.");
        LocalDateTime expiry=LocalDateTime.now(ZoneOffset.UTC).plusMinutes(15);
        long tx=V2Keys.insert(jdbc,"""
            INSERT INTO dbo.GIAODICHTHANHTOAN(MaVi,SoTien,LoaiGiaoDich,TrangThai,
              PhuongThucTT,KhoaChongTrung,GhiChu,NgayHetHan)
            VALUES(?,?,'TOPUP','PENDING',?,?,N'Awaiting signed gateway IPN',?)
            """,ps->{V2Keys.parameter(ps,1,walletId);V2Keys.parameter(ps,2,amount);
                V2Keys.parameter(ps,3,provider);V2Keys.parameter(ps,4,key);V2Keys.parameter(ps,5,expiry);});
        String ref=(provider.equals("VNPAY")?"HBV":"HBM")+tx;
        jdbc.update("UPDATE dbo.GIAODICHTHANHTOAN SET MaGiaoDichCong=? WHERE MaGiaoDichThanhToan=?",ref,tx);
        Map<String,Object> created=jdbc.queryForMap("""
            SELECT MaGiaoDichThanhToan,MaVi,SoTien,TrangThai,PhuongThucTT,MaGiaoDichCong,NgayHetHan
            FROM dbo.GIAODICHTHANHTOAN WHERE MaGiaoDichThanhToan=?
            """,tx);
        created.put("_created",Boolean.TRUE);
        return created;
    }

    private String vnpayUrl(Map<String,Object> row,String sourceIp) {
        long amount=((BigDecimal)row.get("SoTien")).longValueExact();
        LocalDateTime now=LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        String ip=sourceIp==null||!sourceIp.matches("[0-9A-Fa-f:.]{3,45}")?"127.0.0.1":sourceIp;
        Map<String,String> p=new LinkedHashMap<>();
        p.put("vnp_Version","2.1.0");p.put("vnp_Command","pay");
        p.put("vnp_TmnCode",cfg.value("VNPAY","tmn-code"));
        p.put("vnp_Amount",String.valueOf(Math.multiplyExact(amount,100)));
        p.put("vnp_CurrCode","VND");p.put("vnp_TxnRef",String.valueOf(row.get("MaGiaoDichCong")));
        p.put("vnp_OrderInfo","Nap tien vi HueBid "+row.get("MaGiaoDichCong"));
        p.put("vnp_OrderType","other");p.put("vnp_Locale","vn");p.put("vnp_IpAddr",ip);
        p.put("vnp_CreateDate",VNP_TIME.format(now));
        p.put("vnp_ExpireDate",VNP_TIME.format(now.plusMinutes(15)));
        p.put("vnp_ReturnUrl",cfg.publicBase()+"/api/v1/wallet/payment-return/vnpay");
        String hash=GatewaySignature.vnpayHash(p,cfg.value("VNPAY","hash-secret"));
        return cfg.vnpayEndpoint()+"?"+GatewaySignature.query(p)+"&vnp_SecureHash="+hash;
    }

    private String momoUrl(Map<String,Object> row) {
        String order=String.valueOf(row.get("MaGiaoDichCong"));
        String request=UUID.randomUUID().toString().replace("-","");
        Map<String,String> values=new LinkedHashMap<>();
        values.put("partnerCode",cfg.value("MOMO","partner-code"));
        values.put("requestId",request);values.put("amount",((BigDecimal)row.get("SoTien")).toBigIntegerExact().toString());
        values.put("orderId",order);values.put("orderInfo","Nap tien vi HueBid "+order);
        values.put("redirectUrl",cfg.publicBase()+"/api/v1/wallet/payment-return/momo");
        values.put("ipnUrl",cfg.publicBase()+"/api/v1/wallet/webhooks/momo");
        values.put("requestType","payWithMethod");values.put("extraData","");
        String signature=GatewaySignature.hmac("HmacSHA256",cfg.value("MOMO","secret-key"),
                GatewaySignature.momoRequestData(values,cfg.value("MOMO","access-key")));
        Map<String,Object> payload=new LinkedHashMap<>(values);
        payload.put("signature",signature);payload.put("lang","vi");
        // Persist the request ID BEFORE the provider call so an early IPN can be verified.
        jdbc.update("UPDATE dbo.GIAODICHTHANHTOAN SET GhiChu=? WHERE MaGiaoDichThanhToan=? AND TrangThai='PENDING'",
                "MOMO_REQUEST:"+request,number(row,"MaGiaoDichThanhToan"));
        // HTTP call is outside the database transaction; callback can find the committed transaction.
        try {
            String content=mapper.writeValueAsString(payload);
            HttpRequest http=HttpRequest.newBuilder(URI.create(cfg.momoEndpoint()))
                    .timeout(Duration.ofSeconds(12))
                    .header("Content-Type","application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(content)).build();
            try(HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
                HttpResponse<String> response=client.send(http,HttpResponse.BodyHandlers.ofString());
                if(response.statusCode()!=200)throw new IllegalStateException("Gateway returned HTTP "+response.statusCode());
                JsonNode result=mapper.readTree(response.body());
                if(result.path("resultCode").asInt(-1)!=0 || !order.equals(result.path("orderId").asText())
                        || !request.equals(result.path("requestId").asText()))
                    throw new IllegalStateException("MoMo did not accept this checkout request");
                String payUrl=result.path("payUrl").asText("");
                URI uri=URI.create(payUrl);
                if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null
                        || !(uri.getHost().equals("momo.vn")||uri.getHost().endsWith(".momo.vn")))
                    throw new IllegalStateException("Invalid MoMo checkout origin");
                // Persist requestId for verifying MoMo IPN, but never persist secret or checkout credentials.
                jdbc.update("UPDATE dbo.GIAODICHTHANHTOAN SET GhiChu=? WHERE MaGiaoDichThanhToan=? AND TrangThai='PENDING'",
                        "MOMO_REQUEST:"+request,number(row,"MaGiaoDichThanhToan"));
                return payUrl;
            }
        } catch(Exception e) {
            // Keep PENDING for reconciliation; provider may have created the payment before timeout.
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Không thể tạo liên kết MoMo. Giao dịch vẫn chờ đối soát; không nạp lại ngay.");
        }
    }

    private static long number(Map<String,Object> row,String key) {return ((Number)row.get(key)).longValue();}
    private Map<String,Object> sanitized(Map<String,Object> row,String url) {
        Map<String,Object> out=new LinkedHashMap<>();
        out.put("maGiaoDichThanhToan",number(row,"MaGiaoDichThanhToan"));
        out.put("phuongThucTT",row.get("PhuongThucTT"));
        out.put("soTien",row.get("SoTien"));
        out.put("trangThai",row.get("TrangThai"));
        out.put("maThamChieu",row.get("MaGiaoDichCong"));
        Object expiry=row.get("NgayHetHan");
        if(expiry instanceof Timestamp ts)out.put("ngayHetHan",ts.toInstant().toString());
        else if(expiry instanceof LocalDateTime dt)out.put("ngayHetHan",dt.toInstant(ZoneOffset.UTC).toString());
        if(url!=null)out.put("checkoutUrl",url);
        return out;
    }

    public Map<String,Object> status(long userId,long id) {
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT g.MaGiaoDichThanhToan,g.MaVi,g.SoTien,g.TrangThai,g.PhuongThucTT,g.MaGiaoDichCong,g.NgayHetHan
            FROM dbo.GIAODICHTHANHTOAN g JOIN dbo.VIDIENTU v ON v.MaVi=g.MaVi
            WHERE g.MaGiaoDichThanhToan=? AND v.MaNguoiDung=?
              AND g.LoaiGiaoDich='TOPUP' AND g.PhuongThucTT IN('VNPAY','MOMO')
            """,id,userId);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy giao dịch.");
        return sanitized(rows.get(0),null);
    }

    public Map<String,Object> latest(long userId) {
        List<Map<String,Object>> rows=jdbc.queryForList("""
            SELECT TOP(1) g.MaGiaoDichThanhToan,g.MaVi,g.SoTien,g.TrangThai,g.PhuongThucTT,g.MaGiaoDichCong,g.NgayHetHan
            FROM dbo.GIAODICHTHANHTOAN g JOIN dbo.VIDIENTU v ON v.MaVi=g.MaVi
            WHERE v.MaNguoiDung=? AND g.LoaiGiaoDich='TOPUP'
              AND g.PhuongThucTT IN('VNPAY','MOMO') ORDER BY g.MaGiaoDichThanhToan DESC
            """,userId);
        return rows.isEmpty()?null:sanitized(rows.get(0),null);
    }

    public String vnpayIpn(Map<String,String> params) {
        if(!cfg.ready("VNPAY",database()))return "99";
        if(!cfg.value("VNPAY","tmn-code").equals(params.get("vnp_TmnCode")))return "97";
        if(!GatewaySignature.sameDigest(params.get("vnp_SecureHash"),
                GatewaySignature.vnpayHash(params,cfg.value("VNPAY","hash-secret"))))return "97";
        String ref=params.getOrDefault("vnp_TxnRef","");
        if(!ref.matches("HBV[0-9]+"))return "01";
        try {
            BigDecimal paid=new BigDecimal(params.get("vnp_Amount")).divideToIntegralValue(BigDecimal.valueOf(100));
            if(new BigDecimal(params.get("vnp_Amount")).remainder(BigDecimal.valueOf(100)).signum()!=0)return "04";
            boolean ok="00".equals(params.get("vnp_ResponseCode"))
                    && "00".equals(params.get("vnp_TransactionStatus"));
            return settle("VNPAY",ref,paid,params.get("vnp_TransactionNo"),ok,null);
        } catch(Exception e){return "99";}
    }

    public String momoIpn(JsonNode payload) {
        if(!cfg.ready("MOMO",database()))return "DISABLED";
        Map<String,String> p=new LinkedHashMap<>();
        for(String field:List.of("partnerCode","requestId","amount","orderId","orderInfo","orderType",
                "transId","resultCode","message","payType","responseTime","extraData","signature")) {
            JsonNode v=payload.get(field);
            if(v==null||v.isNull())return "INVALID";
            p.put(field,v.asText());
        }
        if(!cfg.value("MOMO","partner-code").equals(p.get("partnerCode")))return "INVALID";
        String digest=GatewaySignature.hmac("HmacSHA256",cfg.value("MOMO","secret-key"),
                GatewaySignature.momoIpnData(p,cfg.value("MOMO","access-key")));
        if(!GatewaySignature.sameDigest(p.get("signature"),digest))return "INVALID";
        String ref=p.get("orderId");
        if(!ref.matches("HBM[0-9]+"))return "INVALID";
        try {
            BigDecimal paid=new BigDecimal(p.get("amount"));
            boolean success="0".equals(p.get("resultCode"));
            return settle("MOMO",ref,paid,p.get("transId"),success,p.get("requestId"));
        }catch(Exception e){return "INVALID";}
    }

    private String settle(String provider,String reference,BigDecimal paid,String providerTxn,
                          boolean success,String requestId) {
        if(providerTxn==null||!providerTxn.matches("[A-Za-z0-9._:-]{1,150}")||paid.signum()<=0)return "04";
        return transaction.execute(status -> {
            // Same row-lock order as the SePay QR code: wallet first, payment second.
            List<Map<String,Object>> candidates=jdbc.queryForList("""
                SELECT MaVi FROM dbo.GIAODICHTHANHTOAN
                WHERE MaGiaoDichCong=? AND LoaiGiaoDich='TOPUP' AND PhuongThucTT=?
                """,reference,provider);
            if(candidates.isEmpty())return "01";
            long walletId=number(candidates.get(0),"MaVi");
            List<Map<String,Object>> wallets=jdbc.queryForList("""
                SELECT MaVi,MaNguoiDung,SoDuKhaDung,SoDuBiKhoa,TrangThai
                FROM dbo.VIDIENTU WITH(UPDLOCK,HOLDLOCK) WHERE MaVi=?
                """,walletId);
            if(wallets.isEmpty())return "99";
            Map<String,Object> w=wallets.get(0);
            List<Map<String,Object>> transactions=jdbc.queryForList("""
                SELECT MaGiaoDichThanhToan,MaVi,SoTien,TrangThai,PhuongThucTT,NgayHetHan,GhiChu
                FROM dbo.GIAODICHTHANHTOAN WITH(UPDLOCK,HOLDLOCK)
                WHERE MaGiaoDichCong=? AND MaVi=? AND LoaiGiaoDich='TOPUP' AND PhuongThucTT=?
                """,reference,walletId,provider);
            if(transactions.isEmpty())return "01";
            Map<String,Object> payment=transactions.get(0);
            if("SUCCESS".equals(payment.get("TrangThai")))return "02";
            if(((BigDecimal)payment.get("SoTien")).compareTo(paid)!=0)return "04";
            if(requestId!=null&&!String.valueOf(payment.get("GhiChu")).equals("MOMO_REQUEST:"+requestId))
                return "97";
            if("EXPIRED".equals(payment.get("TrangThai")) && success){
                // Money can arrive after checkout expiry. Preserve it for manual review;
                // do not silently discard a verified successful transfer.
                jdbc.update("""
                    UPDATE dbo.GIAODICHTHANHTOAN
                    SET TrangThai='REVIEW',MaGiaoDichNhaCungCap=?,
                        GhiChu=N'Paid after checkout expiry; manual reconciliation required',
                        NgayCapNhat=SYSUTCDATETIME()
                    WHERE MaGiaoDichThanhToan=? AND TrangThai='EXPIRED'
                    """,providerTxn,number(payment,"MaGiaoDichThanhToan"));
                return "00";
            }
            if(!"PENDING".equals(payment.get("TrangThai")))return "02";
            LocalDateTime expire=payment.get("NgayHetHan") instanceof Timestamp ts
                    ?ts.toLocalDateTime(): (LocalDateTime)payment.get("NgayHetHan");
            if(expire!=null&&LocalDateTime.now(ZoneOffset.UTC).isAfter(expire)) {
                jdbc.update("UPDATE dbo.GIAODICHTHANHTOAN SET TrangThai='REVIEW',GhiChu=N'Late paid gateway IPN: manual reconciliation required' WHERE MaGiaoDichThanhToan=?",
                        number(payment,"MaGiaoDichThanhToan"));
                return "00";
            }
            if(!success){
                jdbc.update("UPDATE dbo.GIAODICHTHANHTOAN SET TrangThai='FAILED',NgayCapNhat=SYSUTCDATETIME() WHERE MaGiaoDichThanhToan=? AND TrangThai='PENDING'",
                        number(payment,"MaGiaoDichThanhToan"));
                return "00";
            }
            if(!"ACTIVE".equals(w.get("TrangThai")))return "99";
            BigDecimal before=(BigDecimal)w.get("SoDuKhaDung"),locked=(BigDecimal)w.get("SoDuBiKhoa");
            int n=jdbc.update("""
                UPDATE dbo.GIAODICHTHANHTOAN SET TrangThai='SUCCESS',MaGiaoDichNhaCungCap=?,
                    NgayThanhToan=SYSUTCDATETIME(),NgayCapNhat=SYSUTCDATETIME()
                WHERE MaGiaoDichThanhToan=? AND TrangThai='PENDING'
                """,providerTxn,number(payment,"MaGiaoDichThanhToan"));
            if(n!=1)return "02";
            jdbc.update("""
                UPDATE dbo.VIDIENTU SET SoDuKhaDung=SoDuKhaDung+?,NgayCapNhat=SYSUTCDATETIME()
                WHERE MaVi=? AND TrangThai='ACTIVE'
                """,paid,number(w,"MaVi"));
            jdbc.update("""
                INSERT INTO dbo.SOGIAODICHVI(MaVi,MaGiaoDichThanhToan,LoaiGiaoDich,SoTien,
                    SoDuKhaDungTruoc,SoDuKhaDungSau,SoDuKhoaTruoc,SoDuKhoaSau,NoiDung)
                VALUES(?,?,'TOPUP',?,?,?,?,?,?)
                """,number(w,"MaVi"),number(payment,"MaGiaoDichThanhToan"),paid,
                    before,before.add(paid),locked,locked,"Verified "+provider+" IPN");
            long txId=number(payment,"MaGiaoDichThanhToan");
            sns.notifyUser(number(w,"MaNguoiDung"),"PAYMENT",
                    "Nạp tiền vào ví thành công",
                    "HueBid đã xác minh giao dịch " + provider + " #" + txId
                            + " và cộng " + paid.toPlainString() + " VND vào ví.",
                    "WALLET",txId,"#/wallet","WALLET-TOPUP-"+txId);
            return "00";
        });
    }
}
