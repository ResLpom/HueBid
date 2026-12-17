package com.huebid.backend.product.media;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Validates actual file signatures, not the client-supplied name or Content-Type. */
public final class MediaSignatureValidator {
    private MediaSignatureValidator() {}
    public record Validated(String extension, String mime) {}

    public static Validated inspect(Path path, MediaKind kind) throws IOException {
        byte[] header;
        try (InputStream in = Files.newInputStream(path)) { header = in.readNBytes(32); }
        boolean png = header.length >= 8 && (header[0] & 0xff) == 0x89
                && header[1] == 'P' && header[2] == 'N' && header[3] == 'G'
                && (header[4] & 0xff) == 13 && (header[5] & 0xff) == 10
                && (header[6] & 0xff) == 26 && (header[7] & 0xff) == 10;
        boolean jpeg = header.length >= 3 && (header[0] & 0xff) == 0xff
                && (header[1] & 0xff) == 0xd8 && (header[2] & 0xff) == 0xff;
        boolean pdf = header.length >= 5 && header[0] == '%' && header[1] == 'P'
                && header[2] == 'D' && header[3] == 'F' && header[4] == '-';
        boolean mp4 = header.length >= 16 && header[4] == 'f'
                && header[5] == 't' && header[6] == 'y' && header[7] == 'p'
                && firstBoxSize(header) >= 16 && firstBoxSize(header) <= Files.size(path);

        if (png || jpeg) {
            if (kind == MediaKind.VIDEO) throw new IllegalArgumentException("VIDEO chi nhan MP4");
            verifyImage(path, png ? "png" : "jpeg");
            return png ? new Validated("png", "image/png") : new Validated("jpg", "image/jpeg");
        }
        if (mp4 && kind == MediaKind.VIDEO) return new Validated("mp4", "video/mp4");
        if (pdf && (kind == MediaKind.DOCUMENT || kind == MediaKind.APPRAISAL))
            return new Validated("pdf", "application/pdf");
        throw new IllegalArgumentException(switch (kind) {
            case IMAGE -> "IMAGE chi nhan JPG/PNG hop le";
            case VIDEO -> "VIDEO chi nhan MP4 hop le";
            case DOCUMENT, APPRAISAL -> "Ho so chi nhan PDF/JPG/PNG hop le";
        });
    }

    private static long firstBoxSize(byte[] header) {
        return ((header[0] & 0xffL) << 24) | ((header[1] & 0xffL) << 16)
                | ((header[2] & 0xffL) << 8) | (header[3] & 0xffL);
    }

    private static void verifyImage(Path path, String expectedFormat) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(path.toFile())) {
            if (in == null) throw new IllegalArgumentException("Anh khong doc duoc");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IllegalArgumentException("Anh khong hop le");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!expectedFormat.equals(format) && !(expectedFormat.equals("jpeg") && format.equals("jpg")))
                    throw new IllegalArgumentException("Noi dung anh khong khop header");
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w < 100 || h < 100 || (long) w * h > 25_000_000L)
                    throw new IllegalArgumentException("Anh phai >=100x100 va <=25MP");
            } finally { reader.dispose(); }
        }
    }
}
