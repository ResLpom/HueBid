package com.huebid.backend.account.service;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import com.huebid.backend.common.exception.BusinessException;

class EkycImageStorageTest {
    @TempDir Path temp;

    private byte[] png(int size) throws Exception {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void storesValidPngOutsideStaticFolder() throws Exception {
        EkycImageStorage store = new EkycImageStorage(temp.toString());
        String key = store.store(7L, new MockMultipartFile("file", "cccd.png",
                "image/png", png(150)));
        assertTrue(key.startsWith("user-7/"));
        assertTrue(key.endsWith(".png"));
        assertTrue(Files.isRegularFile(temp.resolve(key)));
        store.deleteQuietly(key);
        assertFalse(Files.exists(temp.resolve(key)));
    }

    @Test
    void rejectsFakeImage() {
        EkycImageStorage store = new EkycImageStorage(temp.toString());
        assertThrows(BusinessException.class, () -> store.store(7L,
                new MockMultipartFile("file", "fake.jpg", "image/jpeg", "not an image".getBytes())));
    }

    @Test
    void rejectsTooSmallImageDimensions() throws Exception {
        EkycImageStorage store = new EkycImageStorage(temp.toString());
        assertThrows(BusinessException.class, () -> store.store(7L,
                new MockMultipartFile("file", "small.png", "image/png", png(5))));
    }

    @Test
    void rejectsOverFiveMegabytes() {
        EkycImageStorage store = new EkycImageStorage(temp.toString());
        assertThrows(BusinessException.class, () -> store.store(7L,
                new MockMultipartFile("file", "big.png", "image/png",
                        new byte[(int) EkycImageStorage.MAX_IMAGE_BYTES + 1])));
    }
}
