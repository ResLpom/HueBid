package com.huebid.backend.account.service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import com.huebid.backend.common.exception.BusinessException;

/**
 * Optional SMS OTP gateway.
 * In the local dev profile only, an explicit flag can route SMS OTP to the
 * backend terminal for a controlled demo. Otherwise real Twilio is required.
 */
@Component
public class TwilioSmsGateway {
    private static final Logger log = LoggerFactory.getLogger(TwilioSmsGateway.class);

    private final String accountSid;
    private final String authToken;
    private final String from;
    private final boolean demoConsoleEnabled;
    private final String serverAddress;
    private final boolean devProfile;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public TwilioSmsGateway(
            @Value("${huebid.otp.twilio.account-sid:}") String sid,
            @Value("${huebid.otp.twilio.auth-token:}") String token,
            @Value("${huebid.otp.twilio.from:}") String from,
            @Value("${huebid.otp.sms-dev-log-enabled:false}") boolean demoConsoleEnabled,
            @Value("${server.address:}") String serverAddress,
            Environment environment) {
        this.accountSid = sid == null ? "" : sid.trim();
        this.authToken = token == null ? "" : token.trim();
        this.from = from == null ? "" : from.trim();
        this.demoConsoleEnabled = demoConsoleEnabled;
        this.serverAddress = serverAddress == null ? "" : serverAddress.trim();
        this.devProfile = environment.acceptsProfiles(Profiles.of("dev"));
    }

    /** True only for real Twilio credentials or the explicitly enabled local demo. */
    public boolean configured() {
        return demoConsoleMode() || realTwilioConfigured();
    }

    public boolean demoConsoleMode() {
        return demoConsoleEnabled && devProfile
                && ("127.0.0.1".equals(serverAddress) || "localhost".equalsIgnoreCase(serverAddress));
    }

    private boolean realTwilioConfigured() {
        return accountSid.matches("AC[0-9a-fA-F]{32}")
                && !authToken.isBlank()
                && from.matches("\\+[1-9]\\d{7,14}");
    }

    public void send(String localVietnamPhone, String otp) {
        if (localVietnamPhone == null || !localVietnamPhone.matches("0[0-9]{9}")) {
            throw new BusinessException("Số điện thoại không đúng định dạng.");
        }

        // This path is intentionally available only in the dev profile and
        // when Spring Boot is bound to loopback. No real SMS is sent.
        if (demoConsoleMode()) {
            log.warn("HUEBID DEMO OTP | channel=SMS | phone={} | code={} | expires=180s | DEV ONLY - NOT A REAL SMS",
                    maskPhone(localVietnamPhone), otp);
            return;
        }

        if (!realTwilioConfigured()) {
            throw new BusinessException("SMS chưa được cấu hình. Vui lòng chọn Email hoặc bật chế độ demo cục bộ.");
        }

        String to = "+84" + localVietnamPhone.substring(1);
        String body = "HueBid: Ma OTP cua ban la " + otp
                + ". Het han sau 3 phut. Khong cung cap ma cho nguoi khac.";
        String form = "To=" + enc(to) + "&From=" + enc(from) + "&Body=" + enc(body);
        String basic = Base64.getEncoder().encodeToString(
                (accountSid + ":" + authToken).getBytes(StandardCharsets.UTF_8));
        HttpRequest req = HttpRequest.newBuilder(URI.create(
                "https://api.twilio.com/2010-04-01/Accounts/" + accountSid + "/Messages.json"))
                .timeout(Duration.ofSeconds(12))
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        try {
            var res = client.send(req, HttpResponse.BodyHandlers.discarding());
            if (res.statusCode() < 200 || res.statusCode() >= 300) {
                throw new BusinessException("Không gửi được SMS OTP. Kiểm tra cấu hình dịch vụ SMS.");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException("Không gửi được SMS OTP. Vui lòng thử lại sau.");
        } catch (java.io.IOException ex) {
            throw new BusinessException("Không gửi được SMS OTP. Vui lòng thử lại sau.");
        }
    }

    private static String maskPhone(String phone) {
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
