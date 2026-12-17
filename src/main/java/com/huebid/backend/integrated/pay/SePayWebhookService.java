package com.huebid.backend.integrated.pay;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import com.huebid.backend.integrated.sns.SnsService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SePayWebhookService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final SePayQrConfiguration configuration;
    private final SnsService sns;

    public SePayWebhookService(
            JdbcTemplate jdbc,
            ObjectMapper mapper,
            SePayQrConfiguration configuration,
            SnsService sns) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.configuration = configuration;
        this.sns = sns;
    }

    @Transactional
    public void process(byte[] rawBody) {
        if (rawBody == null || rawBody.length == 0 || rawBody.length > 32 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid webhook body");
        }

        final JsonNode payload;
        try {
            payload = mapper.readTree(rawBody);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid SePay JSON payload");
        }

        String providerId = text(payload, "id");
        if (!providerId.matches("[0-9]{1,100}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid SePay transaction id");
        }

        String transferType = text(payload, "transferType").toLowerCase(Locale.ROOT);
        String accountNumber = text(payload, "accountNumber");
        String paymentCode = text(payload, "code").toUpperCase(Locale.ROOT);
        String referenceCode = text(payload, "referenceCode");
        BigDecimal transferAmount = decimal(payload, "transferAmount");
        String transactionDate = text(payload, "transactionDate");

        String sanitizedPayload = sanitizedPayload(
                providerId, text(payload, "gateway"), transactionDate, accountNumber,
                paymentCode, transferType, transferAmount, referenceCode);

        // Unique provider ID + key-range lock prevents concurrent duplicate processing.
        int inserted = jdbc.update("""
            INSERT INTO dbo.SEPAY_WEBHOOK_EVENT
                (ProviderTransactionId, MaNoiDungChuyenKhoan, TransferType,
                 AccountNumber, TransferAmount, ReferenceCode, PayloadJson, TrangThai)
            SELECT ?,?,?,?,?,?,?,'RECEIVED'
            WHERE NOT EXISTS (
                SELECT 1 FROM dbo.SEPAY_WEBHOOK_EVENT WITH (UPDLOCK, HOLDLOCK)
                WHERE ProviderTransactionId=?
            )
            """,
            providerId, paymentCode.isBlank() ? null : paymentCode,
            transferType.isBlank() ? null : transferType,
            accountNumber.isBlank() ? null : accountNumber,
            transferAmount, referenceCode.isBlank() ? null : referenceCode,
            sanitizedPayload, providerId);

        if (inserted == 0) {
            // SePay retried an already accepted provider transaction.
            return;
        }

        if (!"in".equals(transferType)) {
            finishEvent(providerId, "IGNORED_OUT", null, "Not an incoming transfer");
            return;
        }

        if (!configuration.accountNumber().equals(accountNumber)) {
            finishEvent(providerId, "WRONG_ACCOUNT", null,
                    "Recipient account does not match configured HueBid account");
            return;
        }

        if (!paymentCode.matches(configuration.paymentCodePattern())) {
            finishEvent(providerId, "UNMATCHED", null,
                    "Missing or invalid HueBid payment code");
            return;
        }

        // First read discovers the wallet. Then lock wallet before payment row,
        // matching PayService's lock order and reducing deadlock risk.
        List<Map<String, Object>> candidates = jdbc.queryForList("""
            SELECT TOP (1) MaGiaoDichThanhToan,MaVi
            FROM dbo.GIAODICHTHANHTOAN
            WHERE MaNoiDungChuyenKhoan=? AND LoaiGiaoDich='TOPUP'
              AND PhuongThucTT='QR'
            """, paymentCode);

        if (candidates.isEmpty()) {
            finishEvent(providerId, "UNMATCHED", null,
                    "No HueBid top-up matches this payment code");
            return;
        }

        long transactionId = number(candidates.get(0), "MaGiaoDichThanhToan");
        long walletId = number(candidates.get(0), "MaVi");

        Map<String, Object> wallet = jdbc.queryForMap("""
            SELECT MaVi,MaNguoiDung,SoDuKhaDung,SoDuBiKhoa,TrangThai
            FROM dbo.VIDIENTU WITH (UPDLOCK,HOLDLOCK)
            WHERE MaVi=?
            """, walletId);

        Map<String, Object> transaction = jdbc.queryForMap("""
            SELECT MaGiaoDichThanhToan,MaVi,SoTien,TrangThai,MaGiaoDichCong,
                   MaNoiDungChuyenKhoan,
                   CASE WHEN NgayHetHan IS NOT NULL AND NgayHetHan<=SYSUTCDATETIME()
                        THEN 1 ELSE 0 END AS DaHetHan
            FROM dbo.GIAODICHTHANHTOAN WITH (UPDLOCK,HOLDLOCK)
            WHERE MaGiaoDichThanhToan=? AND MaNoiDungChuyenKhoan=?
            """, transactionId, paymentCode);

        if (number(transaction, "MaVi") != walletId) {
            finishEvent(providerId, "UNMATCHED", transactionId, "Wallet mismatch");
            return;
        }

        String status = String.valueOf(transaction.get("TrangThai"));
        if ("EXPIRED".equalsIgnoreCase(status) || number(transaction, "DaHetHan") == 1) {
            markReview(transactionId,
                    "Late QR transfer received after payment expiry");
            finishEvent(providerId, "LATE_PAYMENT", transactionId,
                    "Transfer arrived after QR expiry; manual reconciliation required");
            return;
        }
        if (!"PENDING".equalsIgnoreCase(status)
                || transaction.get("MaGiaoDichCong") != null) {
            finishEvent(providerId, "DUPLICATE_CODE", transactionId,
                    "Payment code is no longer awaiting payment");
            return;
        }

        BigDecimal expectedAmount = decimal(transaction, "SoTien");
        if (transferAmount == null || transferAmount.signum() <= 0
                || transferAmount.stripTrailingZeros().scale() > 0
                || transferAmount.compareTo(expectedAmount) != 0) {
            markReview(transactionId,
                    "QR transfer amount mismatch; manual reconciliation required");
            finishEvent(providerId, "AMOUNT_MISMATCH", transactionId,
                    "Incoming amount does not exactly match requested top-up");
            return;
        }

        if (!"ACTIVE".equalsIgnoreCase(String.valueOf(wallet.get("TrangThai")))) {
            markReview(transactionId,
                    "Wallet is not ACTIVE; manual reconciliation required");
            finishEvent(providerId, "WALLET_UNAVAILABLE", transactionId,
                    "Wallet is not active; manual reconciliation required");
            return;
        }

        BigDecimal beforeAvailable = decimal(wallet, "SoDuKhaDung");
        BigDecimal beforeLocked = decimal(wallet, "SoDuBiKhoa");
        BigDecimal afterAvailable = beforeAvailable.add(expectedAmount);

        int updatedTransaction = jdbc.update("""
            UPDATE dbo.GIAODICHTHANHTOAN
            SET TrangThai='SUCCESS',
                MaGiaoDichCong=?,
                NgayThanhToan=SYSUTCDATETIME(),
                NgayCapNhat=SYSUTCDATETIME(),
                GhiChu=N'SePay QR webhook verified; wallet credited'
            WHERE MaGiaoDichThanhToan=? AND TrangThai='PENDING'
              AND MaGiaoDichCong IS NULL
            """, "SEPAY:" + providerId, transactionId);

        if (updatedTransaction != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Top-up state changed while processing SePay webhook");
        }

        int updatedWallet = jdbc.update("""
            UPDATE dbo.VIDIENTU
            SET SoDuKhaDung=?,NgayCapNhat=SYSUTCDATETIME()
            WHERE MaVi=? AND TrangThai='ACTIVE'
            """, afterAvailable, walletId);
        if (updatedWallet != 1) {
            throw new IllegalStateException("Wallet update failed; transaction rolled back");
        }

        jdbc.update("""
            INSERT INTO dbo.SOGIAODICHVI
                (MaVi,MaGiaoDichThanhToan,MaKhoanKhoa,MaDonHang,
                 LoaiGiaoDich,SoTien,SoDuKhaDungTruoc,SoDuKhaDungSau,
                 SoDuKhoaTruoc,SoDuKhoaSau,NoiDung)
            VALUES(?,?,NULL,NULL,'TOPUP',?,?,?,?,?,?)
            """,
            walletId, transactionId, expectedAmount,
            beforeAvailable, afterAvailable, beforeLocked, beforeLocked,
            "Nạp tiền QR qua SePay · " + paymentCode);

        sns.notifyUser(number(wallet, "MaNguoiDung"), "PAYMENT",
                "Nạp tiền vào ví thành công",
                "HueBid đã xác minh giao dịch QR " + paymentCode
                        + " và cộng " + expectedAmount.toPlainString() + " VND vào ví.",
                "WALLET", transactionId, "#/wallet",
                "WALLET-TOPUP-" + transactionId);

        finishEvent(providerId, "PAID", transactionId,
                "Verified and wallet credited");
    }

    private void markReview(long transactionId, String reason) {
        jdbc.update("""
            UPDATE dbo.GIAODICHTHANHTOAN
            SET TrangThai='REVIEW',GhiChu=?,NgayCapNhat=SYSUTCDATETIME()
            WHERE MaGiaoDichThanhToan=? AND TrangThai IN ('PENDING','EXPIRED')
            """, reason, transactionId);
    }

    private void finishEvent(String providerId, String status, Long transactionId, String reason) {
        int updated=jdbc.update("""
            UPDATE dbo.SEPAY_WEBHOOK_EVENT
            SET TrangThai=?,MaGiaoDichThanhToan=?,LyDoXuLy=?,
                NgayXuLy=SYSUTCDATETIME()
            WHERE ProviderTransactionId=?
            """, status, transactionId, reason, providerId);
        if(updated!=1) {
            throw new IllegalStateException("SePay webhook audit event could not be finalized");
        }
    }

    private String sanitizedPayload(
            String id, String gateway, String transactionDate, String accountNumber,
            String code, String transferType, BigDecimal amount, String referenceCode) {
        ObjectNode node = mapper.createObjectNode();
        node.put("id", id);
        node.put("gateway", gateway);
        node.put("transactionDate", transactionDate);
        node.put("accountNumber", accountNumber);
        node.put("code", code);
        node.put("transferType", transferType);
        if (amount != null) node.put("transferAmount", amount);
        node.put("referenceCode", referenceCode);
        try {
            return mapper.writeValueAsString(node);
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot serialize SePay audit payload", ex);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? "" : value.asText("").trim();
    }

    private static BigDecimal decimal(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || value.isNull() || value.asText().isBlank()) return null;
        try {
            return new BigDecimal(value.asText());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static BigDecimal decimal(Map<String, Object> row, String field) {
        Object value = row.get(field);
        if (value instanceof BigDecimal amount) return amount;
        if (value instanceof Number number) return BigDecimal.valueOf(number.doubleValue());
        if (value == null) return BigDecimal.ZERO;
        return new BigDecimal(value.toString());
    }

    private static long number(Map<String, Object> row, String field) {
        Object value = row.get(field);
        if (value instanceof Number number) return number.longValue();
        return Long.parseLong(String.valueOf(value));
    }
}
