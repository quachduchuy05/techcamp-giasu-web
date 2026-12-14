package techcamp.giasu.service;

import java.math.BigInteger;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Mã hóa nội dung theo RFC 8291 và ký định danh máy chủ (VAPID, RFC 8292), chỉ dùng thư viện có sẵn của Java. */
public final class WebPush {
    private WebPush() {}

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

    public static String encode(byte[] data) { return B64.encodeToString(data); }

    public static byte[] decode(String text) { return Base64.getUrlDecoder().decode(text.replace("=", "")); }

    public static byte[] encrypt(byte[] message, byte[] devicePublic, byte[] authSecret, KeyPair server, byte[] salt)
            throws GeneralSecurityException {
        byte[] serverPublic = point((ECPublicKey) server.getPublic());
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(server.getPrivate());
        agreement.doPhase(publicKey(devicePublic), true);
        byte[] shared = agreement.generateSecret();

        byte[] ikm = hmac(hmac(authSecret, shared), join(ascii("WebPush: info\0"), devicePublic, serverPublic, new byte[]{1}));
        byte[] prk = hmac(salt, ikm);
        byte[] key = java.util.Arrays.copyOf(hmac(prk, ascii("Content-Encoding: aes128gcm\0\u0001")), 16);
        byte[] nonce = java.util.Arrays.copyOf(hmac(prk, ascii("Content-Encoding: nonce\0\u0001")), 12);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        byte[] sealed = cipher.doFinal(join(message, new byte[]{2})); // 2 = khối cuối
        return join(salt, ByteBuffer.allocate(4).putInt(4096).array(), new byte[]{(byte) serverPublic.length}, serverPublic, sealed);
    }

    /** Giá trị tiêu đề Authorization để dịch vụ đẩy biết ai đang gửi. */
    public static String authorization(URI endpoint, KeyPair server, String subject, long expiresEpochSeconds)
            throws GeneralSecurityException {
        String audience = endpoint.getScheme() + "://" + endpoint.getAuthority();
        String unsigned = encode(ascii("{\"typ\":\"JWT\",\"alg\":\"ES256\"}")) + "."
                + encode(("{\"aud\":\"" + audience + "\",\"exp\":" + expiresEpochSeconds + ",\"sub\":\"" + subject + "\"}")
                        .getBytes(StandardCharsets.UTF_8));
        Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initSign(server.getPrivate());
        signature.update(ascii(unsigned));
        return "vapid t=" + unsigned + "." + encode(signature.sign()) + ", k=" + encode(point((ECPublicKey) server.getPublic()));
    }

    public static KeyPair newKeyPair() throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
        return generator.generateKeyPair();
    }

    public static KeyPair keyPair(byte[] privateScalar, byte[] publicPoint) throws GeneralSecurityException {
        PrivateKey secret = KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(new BigInteger(1, privateScalar), curve()));
        return new KeyPair(publicKey(publicPoint), secret);
    }

    public static byte[] scalar(PrivateKey key) { return fixed(((ECPrivateKey) key).getS()); }

    public static byte[] point(ECPublicKey key) {
        return join(new byte[]{4}, fixed(key.getW().getAffineX()), fixed(key.getW().getAffineY()));
    }

    private static PublicKey publicKey(byte[] point) throws GeneralSecurityException {
        if (point.length != 65 || point[0] != 4) throw new GeneralSecurityException("Khóa công khai không hợp lệ");
        ECPoint w = new ECPoint(new BigInteger(1, java.util.Arrays.copyOfRange(point, 1, 33)),
                new BigInteger(1, java.util.Arrays.copyOfRange(point, 33, 65)));
        return KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(w, curve()));
    }

    private static ECParameterSpec curve() throws GeneralSecurityException {
        AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
        parameters.init(new ECGenParameterSpec("secp256r1"));
        return parameters.getParameterSpec(ECParameterSpec.class);
    }

    private static byte[] fixed(BigInteger value) {
        byte[] raw = value.toByteArray(), out = new byte[32];
        int n = Math.min(raw.length, 32);
        System.arraycopy(raw, raw.length - n, out, 32 - n, n);
        return out;
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] ascii(String s) { return s.getBytes(StandardCharsets.US_ASCII); }

    private static byte[] join(byte[]... parts) {
        int length = 0;
        for (byte[] p : parts) length += p.length;
        ByteBuffer buffer = ByteBuffer.allocate(length);
        for (byte[] p : parts) buffer.put(p);
        return buffer.array();
    }
}
