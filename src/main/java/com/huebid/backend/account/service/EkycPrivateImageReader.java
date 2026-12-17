package com.huebid.backend.account.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.huebid.backend.common.exception.BusinessException;

/** Read only a private key belonging to the JWT user. Never return a public URL. */
@Component
public class EkycPrivateImageReader {
    private static final long MAX_BYTES = 5L * 1024L * 1024L;
    private final Path root;

    public EkycPrivateImageReader(
            @Value("${HUEBID_EKYC_STORAGE_DIR:./data-private/ekyc}") String directory) {
        root = Path.of(directory).toAbsolutePath().normalize();
    }

    public byte[] read(Long userId, String key) {
        if (userId == null || userId <= 0 || key == null
                || !key.matches("user-" + userId + "/[a-fA-F0-9-]{36}\\.(jpg|png)")) {
            throw new BusinessException("Tep eKYC khong hop le hoac khong thuoc tai khoan");
        }
        Path folder = root.resolve("user-" + userId).normalize();
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(folder) || Files.isSymbolicLink(root) || Files.isSymbolicLink(folder)
                || Files.isSymbolicLink(path)) {
            throw new BusinessException("Duong dan eKYC khong an toan");
        }
        try {
            if (!Files.isRegularFile(path) || Files.size(path) == 0 || Files.size(path) > MAX_BYTES) {
                throw new BusinessException("Anh eKYC khong ton tai hoac vuot gioi han");
            }
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw new BusinessException("Khong the doc anh eKYC tu vung luu tru rieng");
        }
    }
}
