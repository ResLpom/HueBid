package com.huebid.backend.account.service;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Arrays;

import org.springframework.web.multipart.MultipartFile;

/** Wrap ONLY bytes returned from a trusted liveness provider; do not construct from HTTP input. */
final class EkycTrustedFaceFile implements MultipartFile {
    private final byte[] image;

    EkycTrustedFaceFile(byte[] image) {
        this.image = Arrays.copyOf(image, image.length);
    }

    @Override public String getName() { return "verifiedFace"; }
    @Override public String getOriginalFilename() { return null; }
    @Override public String getContentType() { return null; }
    @Override public boolean isEmpty() { return image.length == 0; }
    @Override public long getSize() { return image.length; }
    @Override public byte[] getBytes() { return Arrays.copyOf(image, image.length); }
    @Override public InputStream getInputStream() { return new ByteArrayInputStream(image); }
    @Override public void transferTo(File destination) throws IOException {
        Files.write(destination.toPath(), image);
    }
}
