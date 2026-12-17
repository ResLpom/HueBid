package com.huebid.backend.account.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EkycRejectRequest(
        @NotBlank(message = "Phai nhap ly do tu choi")
        @Size(min = 10, max = 500, message = "Ly do tu 10 den 500 ky tu")
        String lyDo) { }
