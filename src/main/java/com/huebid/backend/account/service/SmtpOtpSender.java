package com.huebid.backend.account.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.huebid.backend.account.entity.KenhGuiOtp;
import com.huebid.backend.common.exception.BusinessException;

/** Production OTP delivery. SMS is deliberately unavailable until an SMS provider is configured. */
@Component
@Profile("!dev")
public class SmtpOtpSender implements OtpSender {
    private static final Logger log = LoggerFactory.getLogger(SmtpOtpSender.class);

    private final JavaMailSender mailSender;
    private final String from;
    private final String appName;
    private final TwilioSmsGateway sms;

    public SmtpOtpSender(JavaMailSender mailSender,
                         @Value("${huebid.otp.from:}") String from,
                         @Value("${huebid.otp.app-name:HueBid}") String appName,
                         TwilioSmsGateway sms) {
        this.mailSender = mailSender;
        this.sms = sms;
        this.from = from == null ? "" : from.trim();
        this.appName = appName == null || appName.isBlank() ? "HueBid" : appName.trim();
    }

    @Override
    public void send(KenhGuiOtp channel, String recipient, String otp) {
        if (channel==KenhGuiOtp.SMS){sms.send(recipient,otp);return;}
        if (channel != KenhGuiOtp.EMAIL) {
            throw new BusinessException("Kênh OTP không hỗ trợ.");
        }
        if (from.isBlank()) {
            throw new BusinessException("Chưa cấu hình SMTP_FROM để gửi OTP. Hãy liên hệ quản trị viên.");
        }
        if (recipient == null || recipient.isBlank()) {
            throw new BusinessException("Email nhận OTP không hợp lệ.");
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject("Mã xác minh tài khoản " + appName);
        message.setText("Mã OTP của bạn là: " + otp + "\n\n"
                + "Mã có hiệu lực trong 3 phút và chỉ sử dụng một lần.\n"
                + "Nếu bạn không thực hiện yêu cầu này, hãy bỏ qua email.\n\n"
                + appName);
        try {
            mailSender.send(message);
        } catch (MailException ex) {
            // Do not log recipient or OTP. The API returns a generic delivery error.
            log.warn("OTP email delivery failed; exception type={}", ex.getClass().getSimpleName());
            throw new BusinessException("Không gửi được email OTP. Kiểm tra cấu hình SMTP hoặc thử lại sau.");
        }
    }
}
