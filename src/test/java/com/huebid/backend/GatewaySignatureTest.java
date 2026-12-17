package com.huebid.backend;

import com.huebid.backend.integrated.pay.GatewaySignature;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GatewaySignatureTest {
    @Test void knownHmacSha256Vector() {
        assertEquals("f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8",
            GatewaySignature.hmac("HmacSHA256","key","The quick brown fox jumps over the lazy dog"));
    }
    @Test void vnpayCanonicalOrderAndEncoding() {
        assertEquals("a=1&b=a+b", GatewaySignature.query(Map.of("b","a b","a","1")));
    }
    @Test void vnpaySignatureExcludesSecureHash() {
        String key="merchant-test-key";
        String expected=GatewaySignature.vnpayHash(Map.of("vnp_Amount","100000","vnp_TxnRef","HBV4"),key);
        assertTrue(GatewaySignature.sameDigest(expected,
             GatewaySignature.vnpayHash(Map.of("vnp_TxnRef","HBV4","vnp_Amount","100000",
                 "vnp_SecureHash","malicious"),key)));
        assertFalse(GatewaySignature.sameDigest(expected,
             GatewaySignature.vnpayHash(Map.of("vnp_Amount","100100","vnp_TxnRef","HBV4"),key)));
    }
    @Test void rejectAlteredDigest() {
        assertFalse(GatewaySignature.sameDigest("123456","123457"));
        assertFalse(GatewaySignature.sameDigest(null,"deadbeef"));
    }
}
