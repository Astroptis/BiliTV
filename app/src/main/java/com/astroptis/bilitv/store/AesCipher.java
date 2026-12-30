package com.astroptis.bilitv.store;

import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class AesCipher {
    public interface Base64Codec {
        String encode(byte[] in);
        byte[] decode(String in);
    }

    private final byte[] key;
    private final Base64Codec codec;
    private final SecureRandom random = new SecureRandom();

    public AesCipher(String keyMaterial, Base64Codec codec) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(keyMaterial.getBytes(Charset.forName("UTF-8")));
            this.key = Arrays.copyOf(digest, 16);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        this.codec = codec;
    }

    public String encrypt(String plain) {
        try {
            byte[] iv = new byte[16];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new IvParameterSpec(iv));
            byte[] body = cipher.doFinal(plain.getBytes(Charset.forName("UTF-8")));
            byte[] packed = new byte[16 + body.length];
            System.arraycopy(iv, 0, packed, 0, 16);
            System.arraycopy(body, 0, packed, 16, body.length);
            return codec.encode(packed);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public String decrypt(String encoded) {
        try {
            byte[] packed = codec.decode(encoded);
            byte[] iv = Arrays.copyOfRange(packed, 0, 16);
            byte[] body = Arrays.copyOfRange(packed, 16, packed.length);
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new IvParameterSpec(iv));
            return new String(cipher.doFinal(body), Charset.forName("UTF-8"));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
