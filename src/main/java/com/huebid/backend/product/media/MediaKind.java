package com.huebid.backend.product.media;

import java.util.Locale;

/** TEPTAISAN.LoaiTep is limited by CK_TEPTAISAN_LoaiTep in Flyway V6. */
public enum MediaKind {
    IMAGE(5L * 1024 * 1024),
    VIDEO(30L * 1024 * 1024),
    DOCUMENT(10L * 1024 * 1024),
    APPRAISAL(10L * 1024 * 1024);

    private final long maxBytes;
    MediaKind(long maxBytes) { this.maxBytes = maxBytes; }
    public long maxBytes() { return maxBytes; }

    public static MediaKind parse(String raw) {
        if (raw == null) throw new IllegalArgumentException("Loai tep bat buoc");
        try { return MediaKind.valueOf(raw.trim().toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Loai tep phai la IMAGE, VIDEO, DOCUMENT hoac APPRAISAL");
        }
    }
}
