package com.huebid.backend.account.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** User confirms OCR fields; the server re-runs OCR and checks an actual provider face session. */
public record EkycSubmitRequest(
        @NotBlank @Pattern(regexp = "[0-9]{12}") String soCccd,
        @NotBlank @Size(max = 150) String hoTen,
        @NotNull LocalDate ngaySinh,
        @NotBlank @Size(max = 500) String faceSessionId
) { }
