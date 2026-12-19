package com.snapfind.cloud;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Any storage that speaks S3, such as Backblaze B2 or Supabase.
 * @param endpoint where the storage is, starting with https://
 * @param region   blank to work it out from a Backblaze or Amazon address
 * @param secret   everything is encrypted with this before it leaves. Losing it loses everything.
 */
@ConfigurationProperties("snapfind.cloud")
public record CloudSettings(boolean on, String endpoint, String region, String bucket, String keyId, String key, String secret) {
    void check() {
        need(endpoint, "SNAPFIND_CLOUD_ENDPOINT");
        need(bucket, "SNAPFIND_CLOUD_BUCKET");
        need(keyId, "SNAPFIND_CLOUD_KEY_ID");
        need(key, "SNAPFIND_CLOUD_KEY");
        need(secret, "SNAPFIND_CLOUD_SECRET");
        if (!endpoint.startsWith("https://") && !endpoint.startsWith("http://localhost:"))
            throw new IllegalStateException("SNAPFIND_CLOUD_ENDPOINT has to start with https://");
        if (secret.length() < 32) throw new IllegalStateException("SNAPFIND_CLOUD_SECRET has to be at least 32 characters");
    }

    private static void need(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalStateException("Cloud storage is on, but " + name + " is missing");
    }

    /** "s3.us-east-005.backblazeb2.com" is in us-east-005. */
    String place() {
        if (region != null && !region.isBlank()) return region;
        String[] host = endpoint.replaceFirst("^https?://", "").split("[.:/]");
        return host.length > 3 && host[0].equals("s3") ? host[1] : "us-east-1";
    }

    /** Never shows the keys. */
    @Override
    public String toString() {
        return "CloudSettings[on=" + on + "]";
    }
}
