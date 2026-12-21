package com.reuseloop.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class OpenLibraryServiceTest {

    @Test
    void normalizesValidIsbn13() {
        assertEquals("9780140328721",
                OpenLibraryService.normalizeIsbn("978-0-14-032872-1"));
    }

    @Test
    void normalizesValidIsbn10WithUppercaseX() {
        assertEquals("080442957X",
                OpenLibraryService.normalizeIsbn("0-8044-2957-x"));
    }

    @Test
    void rejectsAnInvalidChecksum() {
        assertThrows(IllegalArgumentException.class,
                () -> OpenLibraryService.normalizeIsbn("9780140328722"));
    }

    @Test
    void rejectsUnsupportedCharactersAndLengths() {
        assertThrows(IllegalArgumentException.class,
                () -> OpenLibraryService.normalizeIsbn("978-ABC-123"));
    }

    @Test
    void rejectsNullInput() {
        assertThrows(IllegalArgumentException.class,
                () -> OpenLibraryService.normalizeIsbn(null));
    }
}
