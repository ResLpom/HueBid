package com.huebid.backend.integrated.pay;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Signing helpers following VNPAY v2.1.0 and MoMo collection-link API. */
public final class GatewaySignature {
    private GatewaySignature() {}

    public static String hmac(String algorithm, String secret, String payload) {
        try {
            Mac mac = Mac.getInstance(algorithm);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), algorithm));
            byte[] hash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("Could not sign payment request", e);
        }
    }

    public static boolean sameDigest(String a, String b) {
        if (a == null || b == null || !a.matches("[0-9a-fA-F]+") || !b.matches("[0-9a-fA-F]+")) return false;
        return MessageDigest.isEqual(a.toLowerCase().getBytes(StandardCharsets.US_ASCII),
                b.toLowerCase().getBytes(StandardCharsets.US_ASCII));
    }

    public static String query(Map<String,String> params) {
        return new TreeMap<>(params).entrySet().stream()
                .filter(e -> e.getValue() != null && !e.getValue().isBlank())
                .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
                .collect(Collectors.joining("&"));
    }

    private static String encode(String input) {
        return URLEncoder.encode(input, StandardCharsets.UTF_8);
    }

    public static String vnpayHash(Map<String,String> params, String secret) {
        Map<String,String> signed = new java.util.HashMap<>();
        params.forEach((k,v) -> { if (k.startsWith("vnp_") && !k.equals("vnp_SecureHash")
                && !k.equals("vnp_SecureHashType")) signed.put(k,v); });
        return hmac("HmacSHA512", secret, query(signed));
    }

    public static String momoRequestData(Map<String,String> p, String accessKey) {
        return "accessKey=" + accessKey + "&amount=" + p.get("amount")
                + "&extraData=" + p.get("extraData")
                + "&ipnUrl=" + p.get("ipnUrl")
                + "&orderId=" + p.get("orderId")
                + "&orderInfo=" + p.get("orderInfo")
                + "&partnerCode=" + p.get("partnerCode")
                + "&redirectUrl=" + p.get("redirectUrl")
                + "&requestId=" + p.get("requestId")
                + "&requestType=" + p.get("requestType");
    }

    public static String momoIpnData(Map<String,String> p, String accessKey) {
        return "accessKey=" + accessKey + "&amount=" + p.get("amount")
                + "&extraData=" + p.get("extraData")
                + "&message=" + p.get("message")
                + "&orderId=" + p.get("orderId")
                + "&orderInfo=" + p.get("orderInfo")
                + "&orderType=" + p.get("orderType")
                + "&partnerCode=" + p.get("partnerCode")
                + "&payType=" + p.get("payType")
                + "&requestId=" + p.get("requestId")
                + "&responseTime=" + p.get("responseTime")
                + "&resultCode=" + p.get("resultCode")
                + "&transId=" + p.get("transId");
    }
}
