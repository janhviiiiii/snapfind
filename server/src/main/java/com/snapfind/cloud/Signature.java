package com.snapfind.cloud;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Signs a request the way Amazon S3 does (Signature Version 4), so the secret key itself is never sent. */
record Signature(String keyId, String key, String region) {
    private static final String HEADERS = "host;x-amz-content-sha256;x-amz-date";

    /**
     * @param query already in order and encoded
     * @param when  like 20260102T030405Z
     */
    String of(String method, String host, String path, String query, String bodyHash, String when) {
        String day = when.substring(0, 8), scope = day + "/" + region + "/s3/aws4_request";
        String request = String.join("\n", method, path, query, "host:" + host, "x-amz-content-sha256:" + bodyHash, "x-amz-date:" + when, "", HEADERS, bodyHash);
        String toSign = String.join("\n", "AWS4-HMAC-SHA256", when, scope, hash(request));
        byte[] k = ("AWS4" + key).getBytes(StandardCharsets.UTF_8);
        for (String part : new String[]{day, region, "s3", "aws4_request", toSign}) k = mac(k, part);
        return "AWS4-HMAC-SHA256 Credential=" + keyId + "/" + scope + ", SignedHeaders=" + HEADERS + ", Signature=" + HexFormat.of().formatHex(k);
    }

    static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] mac(byte[] key, String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(text.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Never shows the key. */
    @Override
    public String toString() {
        return "Signature";
    }
}
