package com.huebid.backend.account.entity;

/** Ekyc verification status, separate from account status. */
public enum TrangThaiEkyc {
    PENDING_EKYC,
    EKYC_REVIEWING,
    APPROVED,
    REJECTED
}
