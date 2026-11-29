package com.reuseloop.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Creates and checks the short one-time codes used at pickup.
 * Only a SHA-256 hash of the code is stored in the database.
 */
public final class PickupCodes {

    public static final int CODE_LENGTH = 10;
    public static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int GROUP_SIZE = 4;

    private static final SecureRandom RANDOM = new SecureRandom();

    private PickupCodes() {
    }

    /**
     * Generates a new random, display-formatted code such as
     * {@code ABCD-EFGH-JK}.
     */
    public static String generate() {
        StringBuilder raw = new StringBuilder(CODE_LENGTH);
        for (int index = 0; index < CODE_LENGTH; index++) {
            raw.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return format(raw.toString());
    }

    /**
     * Normalizes a user-supplied code for hashing: upper-case and only
     * alphanumeric characters are kept.
     */
    public static String normalize(String code) {
        String upper = code.toUpperCase(Locale.ROOT);
        StringBuilder normalized = new StringBuilder(upper.length());
        for (int index = 0; index < upper.length(); index++) {
            char character = upper.charAt(index);
            if (Character.isLetterOrDigit(character)) {
                normalized.append(character);
            }
        }
        return normalized.toString();
    }

    /**
     * Returns the hexadecimal SHA-256 hash of the normalized code.
     */
    public static String hash(String code) {
        String normalized = normalize(code);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Pickup code must not be blank");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(
                    normalized.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    /**
     * Constant-time comparison of a supplied code with a stored hash.
     */
    public static boolean matches(String suppliedCode, String storedHash) {
        if (suppliedCode == null || storedHash == null) {
            return false;
        }
        String normalized = normalize(suppliedCode);
        if (normalized.isEmpty()) {
            return false;
        }
        byte[] supplied = hash(normalized).getBytes(StandardCharsets.UTF_8);
        byte[] expected = storedHash.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(supplied, expected);
    }

    private static String format(String raw) {
        StringBuilder formatted = new StringBuilder(raw.length() + 2);
        for (int index = 0; index < raw.length(); index++) {
            if (index > 0 && index % GROUP_SIZE == 0) {
                formatted.append('-');
            }
            formatted.append(raw.charAt(index));
        }
        return formatted.toString();
    }
}
