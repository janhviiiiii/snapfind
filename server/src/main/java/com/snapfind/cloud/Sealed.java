package com.snapfind.cloud;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Encrypts files before they leave, with AES-256-GCM, so the storage company can't read them.
 * Each file has a key of its own, made from the secret and some random bytes at the start of the file.
 * It's done in pieces to save memory. Every piece is tied to the file's name, its place and whether it is the last,
 * so a piece can't be changed, moved, left out or passed off as part of another file.
 */
final class Sealed {
    private static final byte[] MARK = {'S', 'F', '1', 0};
    private static final int SALT = 16, TAG = 16;
    static final int PIECE = 1 << 20;
    private final byte[] secret;

    Sealed(String secret) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    void seal(String name, InputStream in, OutputStream out) throws IOException {
        byte[] salt = new byte[SALT];
        new SecureRandom().nextBytes(salt);
        out.write(MARK);
        out.write(salt);
        pieces(Cipher.ENCRYPT_MODE, key(salt), name, in, out, PIECE);
    }

    /** Fails if anything about the file isn't as it was. Whatever was written by then must be thrown away. */
    void open(String name, InputStream in, OutputStream out) throws IOException {
        byte[] mark = in.readNBytes(MARK.length), salt = in.readNBytes(SALT);
        if (!Arrays.equals(mark, MARK) || salt.length != SALT) throw new IOException("A stored file isn't one of ours");
        pieces(Cipher.DECRYPT_MODE, key(salt), name, in, out, PIECE + TAG);
    }

    private static void pieces(int mode, SecretKeySpec key, String name, InputStream in, OutputStream out, int size) throws IOException {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            byte[] piece = in.readNBytes(size);
            for (int n = 0; ; n++) {
                byte[] next = piece.length < size ? new byte[0] : in.readNBytes(size);
                boolean last = next.length == 0;
                cipher.init(mode, key, new GCMParameterSpec(TAG * 8, ByteBuffer.allocate(12).putInt(8, n).array()));
                cipher.updateAAD((name + "|" + n + "|" + last).getBytes(StandardCharsets.UTF_8));
                out.write(cipher.doFinal(piece));
                if (last) return;
                piece = next;
            }
        } catch (GeneralSecurityException e) {
            throw new IOException("A stored file couldn't be opened. It's damaged, or SNAPFIND_CLOUD_SECRET has changed.", e);
        }
    }

    private SecretKeySpec key(byte[] salt) throws IOException {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return new SecretKeySpec(mac.doFinal(salt), "AES");
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }
}
