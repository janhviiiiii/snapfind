package com.snapfind.cloud;

import java.io.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.DigestInputStream;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/** Puts files in cloud storage and gets them back. They're encrypted on the way out and checked on the way in. */
@Component
@ConditionalOnBooleanProperty("snapfind.cloud.on")
class CloudStore {
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final Pattern NAME = Pattern.compile("[a-z0-9][a-z0-9./-]*"), LISTED = Pattern.compile("<Key>([^<]+)</Key>");
    private static final String NOTHING = Signature.hash("");
    private static final int TRIES = 3;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(20)).build();
    private final URI base;
    private final Signature signature;
    private final Sealed sealed;

    CloudStore(CloudSettings settings) {
        settings.check();
        base = URI.create(settings.endpoint().strip().replaceAll("/+$", "") + "/" + settings.bucket().strip());
        signature = new Signature(settings.keyId().strip(), settings.key().strip(), settings.place());
        sealed = new Sealed(settings.secret());
    }

    void put(String name, Path file) throws IOException {
        Path locked = Files.createTempFile("snapfind", ".up");
        try {
            try (var in = Files.newInputStream(file); var out = new BufferedOutputStream(Files.newOutputStream(locked))) {
                sealed.seal(name, in, out);
            }
            expect(send("PUT", "/" + name, "", BodyPublishers.ofFile(locked), hash(locked)), 200);
        } finally {
            Files.deleteIfExists(locked);
        }
    }

    /**
     * Brings a file back. It only appears at {@code to} once all of it has arrived and been checked.
     * @return false if there is no such file. Any other trouble is an error, so a bad connection is never mistaken for an empty library.
     */
    boolean get(String name, Path to) throws IOException {
        var res = send("GET", "/" + name, "", BodyPublishers.noBody(), NOTHING);
        try (InputStream in = res.body()) {
            if (res.statusCode() != 200) {
                String why = text(in);
                if (res.statusCode() == 404 && why.contains("NoSuchKey")) return false;
                throw new IOException("The storage said " + res.statusCode() + ": " + why);
            }
            Files.createDirectories(to.getParent());
            Path part = Files.createTempFile(to.getParent(), "arriving", ".part");
            try {
                try (var out = new BufferedOutputStream(Files.newOutputStream(part))) {
                    sealed.open(name, new BufferedInputStream(in), out);
                }
                Files.move(part, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(part);
            }
            return true;
        }
    }

    void delete(String name) throws IOException {
        expect(send("DELETE", "/" + name, "", BodyPublishers.noBody(), NOTHING), 200, 204, 404);
    }

    /** @param folder one person's, ending with a slash */
    void deleteAll(String folder) throws IOException {
        if (!folder.matches("people/[0-9a-f]{32}/")) throw new IllegalArgumentException("Only one person's folder can be deleted");
        for (int round = 0; round < 100; round++) { // each list holds up to 1000 names
            List<String> names = list(folder);
            if (names.isEmpty()) return;
            for (String n : names) delete(n);
        }
    }

    List<String> list(String folder) throws IOException {
        var res = send("GET", "", "list-type=2&prefix=" + URLEncoder.encode(folder, StandardCharsets.UTF_8), BodyPublishers.noBody(), NOTHING);
        List<String> out = new ArrayList<>();
        try (InputStream in = res.body()) {
            if (res.statusCode() != 200) throw new IOException("The storage said " + res.statusCode() + ": " + text(in));
            var m = LISTED.matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            while (m.find()) if (m.group(1).startsWith(folder)) out.add(m.group(1));
        }
        return out;
    }

    /** Tries again when the storage is busy or the connection drops. */
    private HttpResponse<InputStream> send(String method, String name, String query, BodyPublisher body, String hash) throws IOException {
        if (!name.isEmpty() && !NAME.matcher(name.substring(1)).matches()) throw new IllegalArgumentException("Not a name for a stored file");
        String path = base.getPath() + name;
        String host = base.getPort() < 0 ? base.getHost() : base.getHost() + ":" + base.getPort();
        URI to = URI.create(base.getScheme() + "://" + host + path + (query.isEmpty() ? "" : "?" + query));
        try {
            for (int i = 1; ; i++) {
                String when = WHEN.format(Instant.now());
                var req = HttpRequest.newBuilder(to).method(method, body).timeout(Duration.ofMinutes(2))
                        .header("x-amz-date", when).header("x-amz-content-sha256", hash)
                        .header("Authorization", signature.of(method, host, path, query, hash, when)).build();
                try {
                    var res = http.send(req, BodyHandlers.ofInputStream());
                    if (res.statusCode() < 500 && res.statusCode() != 429 || i == TRIES) return res;
                    res.body().close();
                } catch (IOException e) {
                    if (i == TRIES) throw e;
                }
                Thread.sleep(500L * i);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        }
    }

    private static void expect(HttpResponse<InputStream> res, Integer... fine) throws IOException {
        try (InputStream in = res.body()) {
            if (!List.of(fine).contains(res.statusCode())) throw new IOException("The storage said " + res.statusCode() + ": " + text(in));
        }
    }

    private static String text(InputStream in) throws IOException {
        return new String(in.readNBytes(300), StandardCharsets.UTF_8);
    }

    private static String hash(Path file) throws IOException {
        try (var in = new DigestInputStream(Files.newInputStream(file), MessageDigest.getInstance("SHA-256"))) {
            in.transferTo(OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(in.getMessageDigest().digest());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
