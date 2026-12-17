package com.huebid.backend.product.media;

import com.huebid.backend.product.draft.PrdApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Local product media store.
 *
 * New files are always written to the primary root. Existing files can be read
 * from the primary root and one or more legacy roots, allowing deployments to
 * consolidate storage gradually without moving or deleting existing files.
 */
@Component
public class PrivateProductFileStore {
    public record Stored(String key, String safeOriginalName, String mime, long size) {}

    private static final Pattern KEY_PATTERN = Pattern.compile(
            "asset-[1-9][0-9]*/[a-f0-9-]{36}\\.(jpg|png|mp4|pdf)");

    private final Path writeRoot;
    private final List<Path> readRoots;

    /** Spring constructor. Fallback roots are separated with ';' (Windows-friendly). */
    @Autowired
    public PrivateProductFileStore(
            @Value("${HUEBID_PRD_STORAGE_DIR:./data-private/products}") String directory,
            @Value("${HUEBID_PRD_STORAGE_FALLBACK_DIRS:./data-private/products}") String fallbackDirectories) {
        this.writeRoot = normalizeRoot(directory);

        Set<Path> roots = new LinkedHashSet<>();
        roots.add(this.writeRoot); // Always search primary storage first.
        if (fallbackDirectories != null && !fallbackDirectories.isBlank()) {
            for (String value : fallbackDirectories.split(";")) {
                if (value != null && !value.isBlank()) roots.add(normalizeRoot(value));
            }
        }
        this.readRoots = List.copyOf(roots);
    }

    /** Backward-compatible constructor for existing unit tests and direct use. */
    public PrivateProductFileStore(String directory) {
        this(directory, "./data-private/products");
    }

    private static Path normalizeRoot(String directory) {
        if (directory == null || directory.isBlank())
            throw new IllegalArgumentException("HUEBID_PRD_STORAGE_DIR khong duoc de trong");
        return Path.of(directory.trim()).toAbsolutePath().normalize();
    }

    public Stored save(long assetId, MediaKind kind, MultipartFile file) {
        if (file == null || file.isEmpty())
            throw new PrdApiException(HttpStatus.BAD_REQUEST, "File khong duoc rong");
        if (file.getSize() > kind.maxBytes())
            throw new PrdApiException(HttpStatus.PAYLOAD_TOO_LARGE, "File vuot gioi han " + kind.maxBytes() + " bytes");
        if (assetId <= 0) throw new PrdApiException(HttpStatus.BAD_REQUEST, "Ma tai san khong hop le");

        Path pending = null;
        try {
            Path folder = writeRoot.resolve("asset-" + assetId).normalize();
            if (!folder.startsWith(writeRoot)) throw new IllegalArgumentException("Duong dan khong hop le");
            Files.createDirectories(folder);
            if (Files.isSymbolicLink(writeRoot) || Files.isSymbolicLink(folder))
                throw new IllegalArgumentException("Thu muc luu tru khong an toan");

            String id = UUID.randomUUID().toString();
            pending = folder.resolve(id + ".part");
            long actualSize = 0;
            try (InputStream in = file.getInputStream();
                 OutputStream out = Files.newOutputStream(pending, StandardOpenOption.CREATE_NEW)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) {
                    actualSize += n;
                    if (actualSize > kind.maxBytes())
                        throw new PrdApiException(HttpStatus.PAYLOAD_TOO_LARGE, "File vuot dung luong cho phep");
                    out.write(buf, 0, n);
                }
            }
            if (actualSize == 0) throw new IllegalArgumentException("File rong");
            MediaSignatureValidator.Validated valid = MediaSignatureValidator.inspect(pending, kind);
            String key = "asset-" + assetId + "/" + id + "." + valid.extension();
            Path finalPath = folder.resolve(id + "." + valid.extension());
            Files.move(pending, finalPath);
            pending = null;
            return new Stored(key, sanitizeFilename(file.getOriginalFilename(), valid.extension()),
                    valid.mime(), actualSize);
        } catch (PrdApiException ex) {
            throw ex;
        } catch (IllegalArgumentException ex) {
            throw new PrdApiException(HttpStatus.BAD_REQUEST, ex.getMessage());
        } catch (IOException ex) {
            throw new PrdApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Khong the luu file. Kiem tra o dia va quyen thu muc");
        } finally {
            deletePathQuietly(pending);
        }
    }

    /** Search primary storage first, then legacy roots; never return a path outside a configured root. */
    public Path authorizedPath(String key) {
        if (key == null || !KEY_PATTERN.matcher(key).matches())
            throw new PrdApiException(HttpStatus.NOT_FOUND, "Khong tim thay file");

        for (Path candidateRoot : readRoots) {
            Path candidate = candidateRoot.resolve(key).normalize();
            if (isSafeRegularFile(candidateRoot, candidate)) return candidate;
        }
        throw new PrdApiException(HttpStatus.NOT_FOUND, "File khong con ton tai");
    }

    /** Delete the first matching copy, preferring primary storage. */
    public void deleteQuietly(String key) {
        if (key == null || !KEY_PATTERN.matcher(key).matches()) return;
        for (Path candidateRoot : readRoots) {
            Path candidate = candidateRoot.resolve(key).normalize();
            if (!candidate.startsWith(candidateRoot)
                    || Files.isSymbolicLink(candidateRoot)
                    || Files.isSymbolicLink(candidate.getParent())
                    || Files.isSymbolicLink(candidate)) continue;
            if (Files.isRegularFile(candidate)) {
                deletePathQuietly(candidate);
                return;
            }
        }
    }

    private static boolean isSafeRegularFile(Path root, Path file) {
        return file.startsWith(root)
                && !Files.isSymbolicLink(root)
                && !Files.isSymbolicLink(file.getParent())
                && !Files.isSymbolicLink(file)
                && Files.isRegularFile(file);
    }

    private static void deletePathQuietly(Path path) {
        if (path == null) return;
        try { Files.deleteIfExists(path); } catch (IOException ignored) { /* Monitor orphan files in production. */ }
    }

    private static String sanitizeFilename(String original, String ext) {
        String raw = original == null ? "file" : original.replace('\\', '/');
        raw = raw.substring(raw.lastIndexOf('/') + 1).replaceAll("[^\\p{L}\\p{N}._ -]", "_");
        int dot = raw.lastIndexOf('.');
        String base = (dot > 0 ? raw.substring(0, dot) : raw).trim().replaceAll("^[. ]+", "");
        if (base.isBlank()) base = "file";
        if (base.length() > 80) base = base.substring(0, 80);
        return base + "." + ext;
    }
}
