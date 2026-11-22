package com.reuseloop.util;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * PBKDF2-HMAC-SHA256 password hashing with a unique random salt per password.
 *
 * <p>Stored format:</p>
 *
 * <pre>pbkdf2-sha256$&lt;iterations&gt;$&lt;salt base64url&gt;$&lt;hash base64url&gt;</pre>
 *
 * <p>The plaintext password is never persisted or logged. Verification uses a
 * constant-time comparison.</p>
 */
public final class PasswordHasher {

    public static final int DEFAULT_ITERATIONS = 210_000;

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final String PREFIX = "pbkdf2-sha256";
    private static final int SALT_BYTES = 16;
    private static final int HASH_BITS = 256;
    private static final int MAX_ITERATIONS = 2_000_000;

    private final int iterations;
    private final SecureRandom random = new SecureRandom();
    private final Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
    private final Base64.Decoder decoder = Base64.getUrlDecoder();

    public PasswordHasher() {
        this(DEFAULT_ITERATIONS);
    }

    public PasswordHasher(int iterations) {
        if (iterations <= 0 || iterations > MAX_ITERATIONS) {
            throw new IllegalArgumentException("Iterations out of range");
        }
        this.iterations = iterations;
    }

    /**
     * Hashes a password with a fresh 128-bit salt.
     */
    public String hash(String password) {
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Password must not be empty");
        }

        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);

        byte[] hash = derive(password.toCharArray(), salt, iterations);

        return PREFIX + "$" + iterations + "$"
                + encoder.encodeToString(salt) + "$"
                + encoder.encodeToString(hash);
    }

    /**
     * Verifies a candidate password against an encoded hash.
     *
     * @return {@code false} for wrong passwords and for malformed hashes
     */
    public boolean verify(String password, String encodedHash) {
        if (password == null || encodedHash == null) {
            return false;
        }

        try {
            String[] parts = encodedHash.split("\\$");
            if (parts.length != 4 || !PREFIX.equals(parts[0])) {
                return false;
            }

            int storedIterations = Integer.parseInt(parts[1]);
            if (storedIterations <= 0 || storedIterations > MAX_ITERATIONS) {
                return false;
            }

            byte[] salt = decoder.decode(parts[2]);
            byte[] expected = decoder.decode(parts[3]);

            if (salt.length < 8 || expected.length < 16) {
                return false;
            }

            byte[] actual = derive(
                    password.toCharArray(), salt, storedIterations);

            return MessageDigest.isEqual(expected, actual);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static byte[] derive(char[] password, byte[] salt, int rounds) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, rounds, HASH_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(
                    "PBKDF2 is not available in this JVM", exception);
        } finally {
            spec.clearPassword();
        }
    }

    /**
     * Convenience for callers that only need to check the algorithm marker.
     */
    public static boolean isEncodedHash(String value) {
        return value != null
                && value.getBytes(StandardCharsets.US_ASCII).length > 0
                && value.startsWith(PREFIX + "$");
    }
}
