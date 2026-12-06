package studyspace.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.*;
import java.util.Arrays;
import java.util.HexFormat;

public final class PasswordHasher {
    private PasswordHasher() { }
    public static final int ITERATIONS = 600_000;
    private static final SecureRandom RANDOM = new SecureRandom();
    public record Credential(String hash, String salt, int iterations) { }
    public static Credential create(char[] password) {
        byte[] salt = new byte[16]; RANDOM.nextBytes(salt);
        byte[] hash = derive(password, salt, ITERATIONS);
        try { return new Credential(HexFormat.of().formatHex(hash), HexFormat.of().formatHex(salt), ITERATIONS); }
        finally { Arrays.fill(hash, (byte)0); }
    }
    public static boolean verify(char[] password, Credential credential) {
        byte[] actual = derive(password, HexFormat.of().parseHex(credential.salt()), credential.iterations());
        byte[] expected = HexFormat.of().parseHex(credential.hash());
        try { return MessageDigest.isEqual(actual, expected); }
        finally { Arrays.fill(actual, (byte)0); Arrays.fill(expected, (byte)0); }
    }
    private static byte[] derive(char[] password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, 256);
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
        catch (GeneralSecurityException ex) { throw new IllegalStateException("PBKDF2 unavailable", ex); }
        finally { spec.clearPassword(); }
    }
}
