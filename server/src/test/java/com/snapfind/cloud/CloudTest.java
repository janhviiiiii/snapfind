package com.snapfind.cloud;

import static org.junit.jupiter.api.Assertions.*;

import com.snapfind.SnapFindApplication;
import com.sun.net.httpserver.HttpServer;
import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentSkipListMap;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** A web host that wipes its disk: everything has to come back from cloud storage, and nothing may be lost on the way. */
class CloudTest {
    private static final String SECRET = "a made-up secret that is long enough 123", PASSWORD = "violet tractor 88";
    private static final JsonMapper json = new JsonMapper();
    private final HttpClient http = HttpClient.newHttpClient();
    /** A stand-in for the storage company. */
    private final Map<String, byte[]> stored = new ConcurrentSkipListMap<>();
    private HttpServer storage;
    private volatile String broken; // names starting with this fail
    private ConfigurableApplicationContext app;

    @BeforeEach
    void openStorage() throws IOException {
        storage = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        storage.createContext("/", x -> {
            byte[] body = x.getRequestBody().readAllBytes(), answer = new byte[0];
            String path = x.getRequestURI().getPath(), name = path.replaceFirst("^/box/?", "");
            String sent = x.getRequestHeaders().getFirst("x-amz-content-sha256"), auth = String.valueOf(x.getRequestHeaders().getFirst("Authorization"));
            int status = 200;
            if (!auth.startsWith("AWS4-HMAC-SHA256 Credential=id/") || !sha(body).equals(sent)) status = 403;
            else if (broken != null && name.startsWith(broken)) status = 403;
            else if (!path.equals("/box") && !path.startsWith("/box/")) {
                status = 404;
                answer = "<Code>NoSuchBucket</Code>".getBytes();
            } else if (x.getRequestMethod().equals("PUT")) stored.put(name, body);
            else if (x.getRequestMethod().equals("DELETE")) {
                stored.remove(name);
                status = 204;
            } else if (name.isEmpty()) {
                String folder = x.getRequestURI().getQuery().replaceFirst(".*prefix=", "");
                answer = String.join("", stored.keySet().stream().filter(k -> k.startsWith(folder)).limit(2).map(k -> "<Key>" + k + "</Key>").toList()).getBytes();
            } else if (stored.containsKey(name)) answer = stored.get(name);
            else {
                status = 404;
                answer = "<Code>NoSuchKey</Code>".getBytes();
            }
            x.sendResponseHeaders(status, answer.length == 0 ? -1 : answer.length);
            if (answer.length > 0) x.getResponseBody().write(answer);
            x.close();
        });
        storage.start();
    }

    @AfterEach
    void close() {
        if (app != null) app.close();
        storage.stop(0);
    }

    /** A new container with an empty disk. */
    private void start(String... more) {
        if (app != null) app.close();
        app = null;
        List<String> args = new ArrayList<>(List.of("--spring.profiles.active=accounts", "--server.port=0", "--snapfind.cloud.on=true", "--snapfind.cloud.bucket=box",
                "--snapfind.cloud.endpoint=http://localhost:" + storage.getAddress().getPort(), "--snapfind.cloud.key-id=id", "--snapfind.cloud.key=key", "--snapfind.cloud.secret=" + SECRET,
                "--snapfind.data-dir=" + Path.of("target", "test-data", "cloud-" + System.nanoTime()).toAbsolutePath().toString().replace('\\', '/')));
        for (String m : more) args.removeIf(x -> x.startsWith(m.split("=")[0] + "="));
        args.addAll(List.of(more));
        app = SpringApplication.run(SnapFindApplication.class, args.toArray(String[]::new));
    }

    private class Person {
        String cookie = "";

        HttpResponse<byte[]> send(String method, String path, String type, byte[] body) throws Exception {
            var req = HttpRequest.newBuilder(URI.create("http://localhost:" + app.getEnvironment().getProperty("local.server.port") + "/api" + path))
                    .method(method, HttpRequest.BodyPublishers.ofByteArray(body)).header("X-SnapFind", "1").header("Content-Type", type).header("Cookie", cookie).build();
            var res = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
            for (String c : res.headers().allValues("set-cookie")) if (c.startsWith("snapfind=")) cookie = c.split(";")[0];
            return res;
        }

        JsonNode json(String method, String path, String body, int expected) throws Exception {
            var res = send(method, path, "application/json", body.getBytes(StandardCharsets.UTF_8));
            assertEquals(expected, res.statusCode(), path + " " + new String(res.body()));
            return res.body().length == 0 ? null : json.readTree(res.body());
        }

        Person join(String name) throws Exception {
            json("POST", "/account/sign-up", "{\"name\":\"" + name + "\",\"email\":\"" + name + "@example.com\",\"password\":\"" + PASSWORD + "\"}", 200);
            return this;
        }

        String add(String name, byte[] file) throws Exception {
            var out = new ByteArrayOutputStream();
            out.write(("--xx\r\nContent-Disposition: form-data; name=\"files\"; filename=\"" + name + "\"\r\n\r\n").getBytes());
            out.write(file);
            out.write("\r\n--xx--\r\n".getBytes());
            var res = send("POST", "/snaps", "multipart/form-data; boundary=xx", out.toByteArray());
            String id = json.readTree(res.body()).get(0).get("id").asString();
            for (int i = 0; i < 300 && json("GET", "/status", "", 200).get("waiting").asInt() > 0; i++) Thread.sleep(100);
            return id;
        }

        int found(String words) throws Exception {
            return json("GET", "/search?q=" + words, "", 200).get("total").asInt();
        }
    }

    private void saved() throws InterruptedException {
        CloudKeeper keeper = app.getBean(CloudKeeper.class);
        for (int i = 0; i < 200 && !keeper.done(); i++) Thread.sleep(50);
        assertTrue(keeper.done());
    }

    private static byte[] picture() throws IOException {
        var img = new BufferedImage(900, 300, BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 900, 300);
        g.setColor(Color.BLACK);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 60));
        g.drawString("Walrus aquarium", 40, 160);
        g.dispose();
        var out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void everythingComesBackAfterTheDiskIsWiped() throws Exception {
        start();
        Person asha = new Person().join("asha"), ravi = new Person().join("ravi");
        byte[] photo = picture();
        String note = asha.add("note.txt", "quokka island diary".getBytes()), pic = asha.add("pic.png", photo);
        asha.json("PATCH", "/snaps/" + note, "{\"tags\":[\"travel\"]}", 200);
        asha.json("POST", "/budget", "{\"amount\":7000}", 200);
        ravi.add("other.txt", "narwhal bay".getBytes());

        start(); // closing has to finish saving first
        assertTrue(asha.json("GET", "/status", "", 200).get("signedIn").asBoolean(), "still logged in");
        assertEquals(1, asha.found("quokka"));
        assertEquals(1, asha.found("aquarium"));
        assertEquals(0, asha.found("narwhal"));
        assertEquals(1, ravi.found("narwhal"));
        assertArrayEquals(photo, asha.send("GET", "/files/" + pic, "x/x", new byte[0]).body());
        assertEquals(200, asha.send("GET", "/thumbs/" + pic, "x/x", new byte[0]).statusCode());
        assertTrue(asha.json("GET", "/tags", "", 200).toString().contains("travel"));
        assertTrue(asha.json("GET", "/money", "", 200).toString().contains("7000"));
        assertEquals(404, ravi.send("GET", "/files/" + pic, "x/x", new byte[0]).statusCode());

        // The storage company can't read any of it
        for (var e : stored.entrySet()) {
            String raw = new String(e.getValue(), StandardCharsets.ISO_8859_1);
            for (String plain : List.of("quokka", "asha", "example.com", "PNG", "snapfind.mv.db")) assertFalse(raw.contains(plain), e.getKey() + " shows " + plain);
        }

        // Deleting deletes there too
        asha.json("PATCH", "/snaps/" + note, "{\"trashed\":true}", 200);
        assertEquals(200, asha.send("DELETE", "/snaps/" + note, "x/x", new byte[0]).statusCode());
        saved();
        assertTrue(stored.keySet().stream().noneMatch(k -> k.contains(note)));
        assertTrue(stored.keySet().stream().anyMatch(k -> k.contains(pic)));
        asha.json("POST", "/account/delete", "{\"password\":\"" + PASSWORD + "\"}", 204);
        saved();
        assertEquals(1, stored.keySet().stream().filter(k -> k.startsWith("people/")).map(k -> k.split("/")[1]).distinct().count(), "only ravi's is left");
        start();
        new Person().json("POST", "/account/sign-in", "{\"email\":\"asha@example.com\",\"password\":\"" + PASSWORD + "\"}", 401);
        assertEquals(1, ravi.found("narwhal"));
    }

    @Test
    void troubleWithTheStorageNeverReplacesRealDataWithEmpty() throws Exception {
        start();
        Person asha = new Person().join("asha");
        asha.add("note.txt", "quokka island diary".getBytes());
        app.close();
        app = null;
        var before = new TreeMap<>(stored);

        broken = "logins";
        assertThrows(Exception.class, this::start, "no logins, no start");
        broken = null;
        assertThrows(Exception.class, () -> start("--snapfind.cloud.secret=" + "x".repeat(40)), "the wrong secret");
        assertThrows(Exception.class, () -> start("--snapfind.cloud.bucket=bx"), "the wrong bucket");
        assertThrows(Exception.class, () -> start("--snapfind.cloud.secret=short"));
        assertThrows(Exception.class, () -> start("--spring.profiles.active=personal"));

        broken = "people";
        start();
        asha.json("GET", "/search?q=quokka", "", 503);
        asha.json("POST", "/budget", "{\"amount\":1}", 503);
        Thread.sleep(1500);
        for (String k : before.keySet()) if (k.startsWith("people/")) assertArrayEquals(before.get(k), stored.get(k), k);
        broken = null;
        assertEquals(1, asha.found("quokka"));

        // Saving that fails is tried again
        broken = "people";
        asha.add("later.txt", "narwhal bay".getBytes());
        Thread.sleep(1500);
        broken = null;
        start();
        assertEquals(1, asha.found("narwhal"));
    }

    @Test
    void sealedFilesCantBeReadOrChanged() throws Exception {
        Sealed sealed = new Sealed(SECRET);
        for (int size : new int[]{0, 1, Sealed.PIECE - 1, Sealed.PIECE, Sealed.PIECE + 1, 2 * Sealed.PIECE + 500}) {
            byte[] plain = new byte[size];
            new Random(size).nextBytes(plain);
            byte[] locked = seal(sealed, "a", plain);
            assertArrayEquals(plain, open(sealed, "a", locked), "size " + size);
            assertFalse(Arrays.equals(locked, seal(sealed, "a", plain)), "never the same twice");
            assertThrows(IOException.class, () -> open(sealed, "b", locked), "another file's name");
            assertThrows(IOException.class, () -> open(new Sealed(SECRET + "x"), "a", locked));
            for (int at : new int[]{5, locked.length / 2, locked.length - 1}) {
                byte[] changed = locked.clone();
                changed[at] ^= 1;
                assertThrows(IOException.class, () -> open(sealed, "a", changed));
            }
            for (int cut : new int[]{1, 16, Math.min(locked.length, 2 * Sealed.PIECE / 2 + 16)})
                assertThrows(IOException.class, () -> open(sealed, "a", Arrays.copyOf(locked, locked.length - cut)), "cut short");
        }
    }

    private static byte[] seal(Sealed s, String name, byte[] plain) throws IOException {
        var out = new ByteArrayOutputStream();
        s.seal(name, new ByteArrayInputStream(plain), out);
        return out.toByteArray();
    }

    private static byte[] open(Sealed s, String name, byte[] locked) throws IOException {
        var out = new ByteArrayOutputStream();
        s.open(name, new ByteArrayInputStream(locked), out);
        return out.toByteArray();
    }

    /** The worked examples in Amazon's own documentation for Signature Version 4. */
    @Test
    void signsLikeAmazonsExamples() {
        var s = new Signature("AKIAIOSFODNN7EXAMPLE", "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY", "us-east-1");
        String host = "examplebucket.s3.amazonaws.com", when = "20130524T000000Z", empty = Signature.hash("");
        assertTrue(s.of("GET", host, "/", "max-keys=2&prefix=J", empty, when).endsWith("Signature=34b48302e7b5fa45bde8084f4b7868a86f0a534bc59db6670ed5711ef69dc6f7"));
        assertTrue(s.of("GET", host, "/", "lifecycle=", empty, when).endsWith("Signature=fea454ca298b7da1c68078a5d1bdbfbbe0d65c699e0f91ac7a200a0136783543"));
        assertFalse(s.toString().contains("wJalr"));
    }

    @Test
    void worksOutTheRegion() {
        assertEquals("us-east-005", new CloudSettings(true, "https://s3.us-east-005.backblazeb2.com", "", "b", "i", "k", "s").place());
        assertEquals("ap-south-1", new CloudSettings(true, "https://x.storage.supabase.co/storage/v1/s3", "ap-south-1", "b", "i", "k", "s").place());
    }

    private static String sha(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
