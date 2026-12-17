package com.huebid.backend.account.service;

import com.huebid.backend.account.entity.KenhGuiOtp;
import com.huebid.backend.common.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Dev: SMTP and real SMS by default. Explicit console-only demo is LOCAL ONLY. */
@Component
@Profile("dev")
public class DevOtpSender implements OtpSender {
    private static final Logger log=LoggerFactory.getLogger(DevOtpSender.class);
    private final JavaMailSender mail;
    private final TwilioSmsGateway sms;
    private final String sender;
    private final boolean printDemoOtp;
    private final String bindAddress;
    public DevOtpSender(JavaMailSender mail,TwilioSmsGateway sms,
        @Value("${huebid.otp.from:}") String from,
        @Value("${huebid.otp.dev-log-enabled:false}") boolean devLogEnabled,
        @Value("${server.address:}") String bindAddress){
        this.mail=mail;this.sms=sms;this.sender=from.trim();
        this.printDemoOtp=devLogEnabled;this.bindAddress=bindAddress.trim();
    }
    @Override public void send(KenhGuiOtp channel,String recipient,String code){
        // SMS goes through the configured gateway; local demo mode is explicitly marked as simulated.
        if(channel==KenhGuiOtp.SMS){sms.send(recipient,code);return;}
        if(printDemoOtp){
            if(!"127.0.0.1".equals(bindAddress)&&!"localhost".equals(bindAddress))
                throw new BusinessException("Ghi OTP demo chỉ được phép khi Backend bind localhost.");
            log.warn("HUEBID DEMO OTP | channel=EMAIL | email={} | code={} | expires=180s | DEV ONLY - NOT AN EMAIL",
                    maskEmail(recipient), code);
            return;
        }
        if(sender.isBlank())throw new BusinessException("Chưa cấu hình SMTP_FROM để gửi OTP Email.");
        SimpleMailMessage m=new SimpleMailMessage();
        m.setFrom(sender);m.setTo(recipient);m.setSubject("Mã OTP HueBid");
        m.setText("Mã OTP của bạn là "+code+". Hiệu lực 3 phút, chỉ dùng một lần.");
        mail.send(m);
    }

    private static String maskEmail(String email) {
        if (email == null || email.isBlank()) return "***";
        int at = email.indexOf('@');
        if (at <= 0) return "***";
        String local = email.substring(0, at);
        String masked = local.length() <= 2
                ? local.charAt(0) + "***"
                : local.substring(0, 2) + "***";
        return masked + email.substring(at);
    }
}
