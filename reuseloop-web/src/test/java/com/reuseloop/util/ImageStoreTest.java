package com.reuseloop.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Unit tests for {@link ImageStore}: image validation, safe storage and path
 * traversal prevention.
 */
class ImageStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void storesValidJpgAndReturnsFileName() throws Exception {
        ImageStore store = new ImageStore(tempDir);
        byte[] jpg = jpgBytes();

        String fileName = store.saveStream("photo.jpg", new ByteArrayInputStream(jpg),
                jpg.length);

        assertEquals(".jpg", fileName.substring(fileName.lastIndexOf('.')));
        assertTrue(Files.isRegularFile(tempDir.resolve(fileName)));
    }

    @Test
    void storesValidPngAndWebp() throws Exception {
        ImageStore store = new ImageStore(tempDir);

        String png = store.saveStream("image.png", new ByteArrayInputStream(pngBytes()),
                pngBytes().length);
        String webp = store.saveStream("image.webp",
                new ByteArrayInputStream(webpBytes()), webpBytes().length);

        assertTrue(png.endsWith(".png"));
        assertTrue(webp.endsWith(".webp"));
        assertTrue(Files.isRegularFile(tempDir.resolve(png)));
        assertTrue(Files.isRegularFile(tempDir.resolve(webp)));
    }

    @Test
    void rejectsNonImageContentEvenWithJpgExtension() throws Exception {
        ImageStore store = new ImageStore(tempDir);

        assertThrows(IllegalArgumentException.class,
                () -> store.saveStream("x.jpg", new ByteArrayInputStream(
                        new byte[] { 1, 2, 3, 4 }), 4));
    }

    @Test
    void rejectsDisallowedExtension() throws Exception {
        ImageStore store = new ImageStore(tempDir);
        byte[] jpg = jpgBytes();

        assertThrows(IllegalArgumentException.class,
                () -> store.saveStream("script.php", new ByteArrayInputStream(jpg),
                        jpg.length));
    }

    @Test
    void rejectsEmptyAndOversizedImage() throws Exception {
        ImageStore store = new ImageStore(tempDir);
        byte[] jpg = jpgBytes();

        assertThrows(IllegalArgumentException.class,
                () -> store.saveStream("empty.jpg", new ByteArrayInputStream(
                        new byte[0]), 0));

        byte[] tooBig = new byte[(int) ImageStore.MAX_BYTES + 1];
        assertThrows(IllegalArgumentException.class,
                () -> store.saveStream("big.jpg", new ByteArrayInputStream(tooBig),
                        tooBig.length));
    }

    @Test
    void rejectsMismatchedExtensionAndContent() throws Exception {
        ImageStore store = new ImageStore(tempDir);
        byte[] jpg = jpgBytes();

        assertThrows(IllegalArgumentException.class,
                () -> store.saveStream("photo.png", new ByteArrayInputStream(jpg),
                        jpg.length));
    }

    @Test
    void pathOfRejectsTraversal() {
        ImageStore store = new ImageStore(tempDir);

        assertThrows(IllegalArgumentException.class,
                () -> store.pathOf("../escape.jpg"));
        assertThrows(IllegalArgumentException.class,
                () -> store.pathOf("folder/evil.jpg"));
        assertThrows(IllegalArgumentException.class,
                () -> store.pathOf(".."));
    }

    @Test
    void storedFileNameIsNeverBrowserFileName() throws Exception {
        ImageStore store = new ImageStore(tempDir);
        byte[] jpg = jpgBytes();

        String fileName = store.saveStream("../../../evil.jpg",
                new ByteArrayInputStream(jpg), jpg.length);

        assertFalse(fileName.contains(".."));
        assertFalse(fileName.contains("/"));
        assertFalse(fileName.contains("\\"));
        assertTrue(fileName.endsWith(".jpg"));
    }

    @Test
    void extensionMatchingIsCaseInsensitive() throws Exception {
        ImageStore store = new ImageStore(tempDir);
        byte[] jpg = jpgBytes();

        String fileName = store.saveStream("PHOTO.JPG", new ByteArrayInputStream(jpg),
                jpg.length);
        assertTrue(fileName.endsWith(".jpg"));
    }

    @Test
    void acceptsJpegExtension() throws Exception {
        ImageStore store = new ImageStore(tempDir);
        byte[] jpg = jpgBytes();

        String fileName = store.saveStream("photo.jpeg", new ByteArrayInputStream(jpg),
                jpg.length);

        // Both .jpg and .jpeg are stored with the canonical detected extension.
        assertTrue(fileName.endsWith(".jpg"));
        assertTrue(Files.isRegularFile(tempDir.resolve(fileName)));
    }

    @Test
    void deleteRemovesStoredFileAndIgnoresUnsafeNames() throws Exception {
        ImageStore store = new ImageStore(tempDir);
        byte[] jpg = jpgBytes();
        String fileName = store.saveStream("photo.jpg",
                new ByteArrayInputStream(jpg), jpg.length);

        assertTrue(store.exists(fileName));
        store.delete(fileName);
        assertFalse(store.exists(fileName));

        // Unsafe or missing names must never escape the upload directory.
        store.delete("../outside.jpg");
        store.delete(null);
        store.delete("");
    }

    private static byte[] jpgBytes() {
        // JPEG SOI marker + APP0.
        return new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF,
                (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F', 0 };
    }

    private static byte[] pngBytes() {
        return new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A };
    }

    private static byte[] webpBytes() {
        // RIFF header + WEBP magic at offset 8.
        byte[] riff = new byte[12];
        riff[0] = 'R'; riff[1] = 'I'; riff[2] = 'F'; riff[3] = 'F';
        riff[8] = 'W'; riff[9] = 'E'; riff[10] = 'B'; riff[11] = 'P';
        return riff;
    }
}
