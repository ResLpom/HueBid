package com.huebid.backend.account.dto;

/** Capture URL/session must come from the trusted provider, never be fabricated. */
public record EkycFaceSessionResponse(String sessionId, String captureUrl) { }
