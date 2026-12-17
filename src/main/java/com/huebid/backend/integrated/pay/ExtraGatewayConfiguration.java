package com.huebid.backend.integrated.pay;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** No gateway is enabled until merchant credentials and public HTTPS callbacks are configured. */
@Component
public class ExtraGatewayConfiguration {
    private final Environment env;
    public ExtraGatewayConfiguration(Environment env) { this.env = env; }
    public String value(String gateway, String property) {
        return env.getProperty("huebid.payment." + gateway.toLowerCase() + "." + property, "").trim();
    }
    public boolean sandbox(String gateway) {
        return Boolean.parseBoolean(env.getProperty("huebid.payment." + gateway.toLowerCase() + ".sandbox", "true"));
    }
    public String publicBase() {
        String v=env.getProperty("huebid.payment.public-base-url", "").trim();
        return v.endsWith("/") ? v.substring(0,v.length()-1) : v;
    }
    public boolean ready(String gateway, String database) {
        if (!gateway.equals("VNPAY") && !gateway.equals("MOMO")) return false;
        if (!Boolean.parseBoolean(value(gateway, "enabled"))) return false;
        // Never turn sandbox test payments into actual HueBid production balance.
        if (!(sandbox(gateway) ? "HueBidDemo".equalsIgnoreCase(database)
                : "HueBid".equalsIgnoreCase(database))) return false;
        if (!publicBase().startsWith("https://") || !publicBase().matches("https://[^\\s/]+.*")) return false;
        if (gateway.equals("VNPAY")) {
            return value(gateway,"tmn-code").matches("[A-Za-z0-9]{8}")
                    && value(gateway,"hash-secret").length() >= 16;
        }
        return !value(gateway,"partner-code").isBlank()
                && !value(gateway,"access-key").isBlank()
                && value(gateway,"secret-key").length() >= 16;
    }
    public String vnpayEndpoint() {
        return sandbox("VNPAY") ? "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html"
            : "https://pay.vnpay.vn/vpcpay.html";
    }
    public String momoEndpoint() {
        return sandbox("MOMO") ? "https://test-payment.momo.vn/v2/gateway/api/create"
            : "https://payment.momo.vn/v2/gateway/api/create";
    }
}
