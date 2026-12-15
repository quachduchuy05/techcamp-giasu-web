package techcamp.giasu.service;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Mã một lần theo thời gian (RFC 6238), dùng với Google Authenticator và các ứng dụng tương tự. */
public final class Totp {
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private Totp() {}

    public static String newSecret() {
        var random = new SecureRandom();
        var s = new StringBuilder();
        for (int i = 0; i < 32; i++) s.append(BASE32.charAt(random.nextInt(32)));
        return s.toString();
    }

    public static String code(String secret, long step) {
        byte[] key = new byte[secret.length() * 5 / 8];
        int buffer = 0, bits = 0, n = 0;
        for (char c : secret.toCharArray()) {
            buffer = (buffer << 5) | BASE32.indexOf(c);
            bits += 5;
            if (bits >= 8) key[n++] = (byte) (buffer >> (bits -= 8));
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] h = mac.doFinal(java.nio.ByteBuffer.allocate(8).putLong(step).array());
            int o = h[h.length - 1] & 0xf;
            int value = ((h[o] & 0x7f) << 24) | ((h[o + 1] & 0xff) << 16) | ((h[o + 2] & 0xff) << 8) | (h[o + 3] & 0xff);
            return String.format("%06d", value % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Chấp nhận mã của 30 giây trước và sau vì đồng hồ điện thoại có thể lệch. */
    public static boolean matches(String secret, String input) {
        if (secret == null || input == null) return false;
        long now = System.currentTimeMillis() / 30_000;
        String typed = input.replace(" ", "");
        return code(secret, now).equals(typed) || code(secret, now - 1).equals(typed) || code(secret, now + 1).equals(typed);
    }
}
