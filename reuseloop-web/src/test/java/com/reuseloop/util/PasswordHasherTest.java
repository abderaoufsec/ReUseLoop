package com.reuseloop.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PasswordHasherTest {

    private final PasswordHasher hasher = new PasswordHasher(50_000);

    @Test
    void hashesWithUniqueSaltAndVerifies() {
        String first = hasher.hash("CorrectHorse123");
        String second = hasher.hash("CorrectHorse123");

        assertNotEquals(first, second, "Every hash must use a fresh salt");
        assertTrue(hasher.verify("CorrectHorse123", first));
        assertTrue(hasher.verify("CorrectHorse123", second));
    }

    @Test
    void rejectsWrongPassword() {
        String hash = hasher.hash("CorrectHorse123");

        assertFalse(hasher.verify("CorrectHorse124", hash));
        assertFalse(hasher.verify("", hash));
        assertFalse(hasher.verify(null, hash));
    }

    @Test
    void storesAlgorithmAndParametersInHash() {
        String hash = hasher.hash("CorrectHorse123");

        assertTrue(hash.startsWith("pbkdf2-sha256$50000$"));
        String[] parts = hash.split("\\$");
        assertEquals(4, parts.length);
        assertFalse(parts[2].isBlank(), "Salt must be present");
        assertFalse(parts[3].isBlank(), "Hash must be present");
        assertFalse(parts[2].equals(parts[3]), "Salt and hash are distinct");
    }

    @Test
    void defaultHasherUsesDocumentedIterationCount() {
        String hash = new PasswordHasher().hash("CorrectHorse123");

        assertTrue(hash.startsWith(
                "pbkdf2-sha256$" + PasswordHasher.DEFAULT_ITERATIONS + "$"));
    }

    @Test
    void rejectsMalformedAndUnsupportedHashes() {
        assertFalse(hasher.verify("CorrectHorse123", null));
        assertFalse(hasher.verify("CorrectHorse123", "plaintext"));
        assertFalse(hasher.verify("CorrectHorse123",
                "pbkdf2-sha256$50000$not-base64!$also-not-base64!"));
        assertFalse(hasher.verify("CorrectHorse123",
                "bcrypt$50000$c2FsdA$aGFzaA"));
        assertFalse(hasher.verify("CorrectHorse123",
                "pbkdf2-sha256$999999999$c2FsdA$aGFzaA"));
    }
}
