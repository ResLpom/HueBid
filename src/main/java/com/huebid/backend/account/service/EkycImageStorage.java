package com.huebid.backend.account.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.huebid.backend.common.exception.BusinessException;

/** Local development file store. No GET/download endpoint is exposed. */
@Component
public class EkycImageStorage {

    public static final long MAX_IMAGE_BYTES = 5L * 1024L * 1024L;
    private static final long MAX_PIXELS = 25_000_000L;
    private static final Set<String> FORMATS = Set.of("jpeg", "png");

    private final Path root;

    public EkycImageStorage(
            @Value("${HUEBID_EKYC_STORAGE_DIR:./data-private/ekyc}") String directory) {
        this.root = Path.of(directory).toAbsolutePath().normalize();
    }

    public String store(Long userId, MultipartFile file) {
        if (userId == null || userId <= 0) {
            throw new BusinessException("Người dùng không hợp lệ");
        }
        if (file == null || file.isEmpty() || file.getSize() > MAX_IMAGE_BYTES) {
            throw new BusinessException("Ảnh phải có dung lượng từ 1 byte đến tối đa 5 MB");
        }

        try {
            byte[] bytes = file.getBytes();
            if (bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES) {
                throw new BusinessException("Ảnh vượt quá 5 MB hoặc trống");
            }
            String extension = validateImage(bytes);
            String key = "user-" + userId + "/" + UUID.randomUUID() + "." + extension;
            Path folder = root.resolve("user-" + userId).normalize();
            Path destination = root.resolve(key).normalize();
            if (!destination.startsWith(root) || !folder.startsWith(root)) {
                throw new BusinessException("Đường dẫn lưu tệp không hợp lệ");
            }
            Files.createDirectories(root);
            Files.createDirectories(folder);
            // Refuse pre-existing symlink dirs; production should use protected object storage.
            if (Files.isSymbolicLink(root) || Files.isSymbolicLink(folder)) {
                throw new BusinessException("Thư mục lưu ảnh không an toàn");
            }
            Files.write(destination, bytes, StandardOpenOption.CREATE_NEW);
            return key; // relative storage key only; never a public URL
        } catch (IOException ex) {
            throw new BusinessException("Không thể lưu ảnh CCCD; hãy thử lại");
        }
    }

    public void deleteQuietly(String key) {
        if (key == null || !key.matches("user-[0-9]+/[a-fA-F0-9-]{36}\\.(jpg|png)")) {
            return;
        }
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root) || Files.isSymbolicLink(target)) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException ignored) {
            // Log/monitor orphan file cleanup in production.
        }
    }

    private String validateImage(byte[] bytes) throws IOException {
        boolean png = bytes.length >= 8
                && (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P'
                && bytes[2] == 'N' && bytes[3] == 'G';
        boolean jpeg = bytes.length >= 4
                && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8;
        if (!png && !jpeg) {
            throw new BusinessException("Chỉ nhận tệp ảnh JPG hoặc PNG hợp lệ");
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (in == null) throw new BusinessException("Không đọc được ảnh");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new BusinessException("Tệp không phải ảnh hợp lệ");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                String format = reader.getFormatName().toLowerCase();
                if (!FORMATS.contains(format)) throw new BusinessException("Chỉ hỗ trợ JPG hoặc PNG");
                if ((png && !"png".equals(format)) || (jpeg && !"jpeg".equals(format))) {
                    throw new BusinessException("Định dạng tệp không khớp nội dung ảnh");
                }
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 100 || height < 100 || (long) width * height > MAX_PIXELS) {
                    throw new BusinessException("Kích thước ảnh không hợp lệ (tối thiểu 100x100, tối đa 25 MP)");
                }
                return "png".equals(format) ? "png" : "jpg";
            } finally {
                reader.dispose();
            }
        }
    }
}
