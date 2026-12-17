package com.huebid.backend.product.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MediaSignatureValidatorTest {
    @TempDir Path root;

    @Test void pngValidAsProductImage() throws Exception {
        Path file = root.resolve("x.bin");
        ImageIO.write(new BufferedImage(120, 120, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
        assertEquals("image/png", MediaSignatureValidator.inspect(file, MediaKind.IMAGE).mime());
    }

    @Test void fakeImageRejected() throws Exception {
        Path file = root.resolve("fake.png");
        Files.writeString(file, "not a png despite filename");
        assertThrows(IllegalArgumentException.class, () ->
                MediaSignatureValidator.inspect(file, MediaKind.IMAGE));
    }

    @Test void pdfOnlyAllowedForDocuments() throws Exception {
        Path file = root.resolve("ownership.bin");
        Files.writeString(file, "%PDF-1.4\n1 0 obj\nendobj\n%%EOF");
        assertEquals("application/pdf", MediaSignatureValidator.inspect(file, MediaKind.DOCUMENT).mime());
        assertThrows(IllegalArgumentException.class, () ->
                MediaSignatureValidator.inspect(file, MediaKind.IMAGE));
    }

    @Test void mp4SignatureAllowedOnlyForVideo() throws Exception {
        Path file = root.resolve("movie.mp4");
        Files.write(file, new byte[]{0,0,0,24,'f','t','y','p','i','s','o','m',0,0,0,0,'i','s','o','m','m','p','4','2'});
        assertEquals("video/mp4", MediaSignatureValidator.inspect(file, MediaKind.VIDEO).mime());
        assertThrows(IllegalArgumentException.class, () ->
                MediaSignatureValidator.inspect(file, MediaKind.DOCUMENT));
    }

    @Test void mediaKindsRejectUnknownAndUseLimits() {
        assertThrows(IllegalArgumentException.class, () -> MediaKind.parse("ADMIN"));
        assertEquals(MediaKind.APPRAISAL, MediaKind.parse(" appraisal "));
        assertEquals(5L * 1024 * 1024, MediaKind.IMAGE.maxBytes());
        assertEquals(30L * 1024 * 1024, MediaKind.VIDEO.maxBytes());
    }
}
