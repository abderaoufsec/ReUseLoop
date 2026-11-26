package com.reuseloop.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import jakarta.servlet.http.Part;

/**
 * Secure storage for uploaded resource images.
 *
 * <p>Uploaded files are validated by magic bytes (not by the browser-supplied
 * content type or file name), size-limited, and stored under a server-generated
 * UUID file name. The original file name is never used on disk, which prevents
 * path traversal and file overwrites. Only image file names are ever returned
 * for storage in the database.</p>
 */
public final class ImageStore {

    static final long MAX_BYTES = 5L * 1024 * 1024; // 5 MB
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final int MAGIC_BYTES = 16;

    private final Path baseDir;

    public ImageStore(Path baseDir) {
        this.baseDir = Objects.requireNonNull(baseDir, "baseDir");
        try {
            Files.createDirectories(baseDir);
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Could not create image upload directory " + baseDir, exception);
        }
    }

    /**
     * Validates and stores an uploaded image part.
     *
     * @return the server-generated file name (for example {@code a1b2c3d4.jpg})
     *         that can be stored in the database and served by {@link
     *         com.reuseloop.controller.ImageServlet}
     * @throws IllegalArgumentException if the part is missing, not an allowed
     *         image, too large, or otherwise unsafe
     */
    public String savePart(Part part) throws IOException {
        Objects.requireNonNull(part, "part");

        String submittedFileName = part.getSubmittedFileName();
        if (submittedFileName == null || submittedFileName.isBlank()) {
            throw new IllegalArgumentException("No image file was provided.");
        }

        long size = part.getSize();
        return saveStream(submittedFileName, part.getInputStream(), size);
    }

    /**
     * Validates and stores image bytes from an input stream. Used by tests and
     * by {@link #savePart(Part)}.
     */
    public String saveStream(String submittedFileName, InputStream input, long size)
            throws IOException {

        Objects.requireNonNull(submittedFileName, "submittedFileName");
        if (submittedFileName.isBlank()) {
            throw new IllegalArgumentException("No image file was provided.");
        }

        String extension = canonicalExtension(extensionOf(submittedFileName));
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException(
                    "Only JPG, PNG and WEBP images are allowed.");
        }

        if (size <= 0) {
            throw new IllegalArgumentException("The image file is empty.");
        }
        if (size > MAX_BYTES) {
            throw new IllegalArgumentException("The image must not exceed 5 MB.");
        }

        byte[] content = readFully(input, size);
        String detected = detectType(content);
        if (detected == null) {
            throw new IllegalArgumentException("The file is not a valid image.");
        }
        if (!detected.equals(extension)) {
            throw new IllegalArgumentException(
                    "The file content does not match its extension.");
        }

        String fileName = UUID.randomUUID().toString() + "." + detected;
        Path target = baseDir.resolve(fileName);
        Files.write(target, content);
        return fileName;
    }

    /**
     * Resolves a stored file name to its path. The file name must be a simple
     * name (no directory separators) so path traversal is impossible.
     */
    public Path pathOf(String fileName) {
        Objects.requireNonNull(fileName, "fileName");
        if (fileName.isBlank()
                || fileName.contains("/")
                || fileName.contains("\\")
                || fileName.equals(".")
                || fileName.equals("..")) {
            throw new IllegalArgumentException("Unsafe image file name: " + fileName);
        }
        return baseDir.resolve(fileName);
    }

    public boolean exists(String fileName) {
        return Files.exists(pathOf(fileName));
    }

    /**
     * Removes a stored image. Used to discard an upload that was accepted by
     * the image validator but rejected later by resource validation, so failed
     * submissions do not leave orphaned files behind. Missing files and unsafe
     * names are ignored.
     */
    public void delete(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return;
        }
        try {
            Files.deleteIfExists(pathOf(fileName));
        } catch (IllegalArgumentException | IOException exception) {
            // Best-effort cleanup only; never fail the user's request for it.
        }
    }

    private static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot <= 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * JPEG may be submitted as {@code .jpg} or {@code .jpeg}; both are stored
     * with the canonical {@code .jpg} extension detected from the content.
     */
    private static String canonicalExtension(String extension) {
        return "jpeg".equals(extension) ? "jpg" : extension;
    }

    /**
     * Reads at most {@code maxBytes} from the stream into a byte array.
     */
    private static byte[] readFully(InputStream input, long maxBytes)
            throws IOException {

        int limit = (int) Math.min(maxBytes, Integer.MAX_VALUE);
        byte[] buffer = new byte[limit];
        int total = 0;
        while (total < limit) {
            int read = input.read(buffer, total, limit - total);
            if (read < 0) {
                break;
            }
            total += read;
        }
        return total == limit ? buffer : java.util.Arrays.copyOf(buffer, total);
    }

    /**
     * Detects the image type from the first bytes. Returns the canonical
     * extension ({@code jpg}, {@code png}, {@code webp}) or {@code null} when
     * the content is not a recognized image.
     */
    private static String detectType(byte[] magic) {
        if (magic.length >= 3 && magic[0] == (byte) 0xFF && magic[1] == (byte) 0xD8
                && magic[2] == (byte) 0xFF) {
            return "jpg";
        }
        if (magic.length >= 8 && magic[0] == (byte) 0x89 && magic[1] == (byte) 0x50
                && magic[2] == (byte) 0x4E && magic[3] == (byte) 0x47) {
            return "png";
        }
        if (magic.length >= 12 && magic[0] == 'R' && magic[1] == 'I' && magic[2] == 'F'
                && magic[3] == 'F' && magic[8] == 'W' && magic[9] == 'E'
                && magic[10] == 'B' && magic[11] == 'P') {
            return "webp";
        }
        return null;
    }

    private ImageStore() {
        throw new AssertionError("unreachable");
    }
}
