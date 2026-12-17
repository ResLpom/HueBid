package com.huebid.backend.account.service;

import com.huebid.backend.account.entity.KenhGuiOtp;

public interface OtpSender {

    void send(
            KenhGuiOtp kenhGui,
            String thongTinLienHe,
            String otp
    );
}