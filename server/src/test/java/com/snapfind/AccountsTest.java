package com.snapfind;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.snapfind.snap.Snap;
import com.snapfind.snap.SnapRepository;
import com.snapfind.store.Current;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;

/** Accounts mode: nobody sees anyone else's things, and the usual ways in are shut. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("accounts")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AccountsTest {
    static final Path dir = Path.of("target", "test-data", "accounts-" + System.nanoTime());
    static final String PASSWORD = "violet tractor 88";
    static final AtomicInteger addresses = new AtomicInteger(1);
    @Autowired MockMvc mvc;
    @Autowired SnapRepository snaps;
    @Autowired JdbcTemplate db;
    final JsonMapper json = new JsonMapper();

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry r) {
        r.add("snapfind.data-dir", () -> dir.toAbsolutePath().toString().replace('\\', '/'));
        r.add("snapfind.accounts.quota-mb", () -> "1");
    }

    /** Someone with a device of their own: an address and a login cookie. */
    class Person {
        final String email = UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        final String address = "203.0.113." + addresses.getAndIncrement();
        String recoveryCode;
        Cookie cookie;
        boolean demo;

        /** The person whose account this is. */
        Person owner() {
            return this;
        }

        Person join() throws Exception {
            var res = account("sign-up", "{\"name\":\"Test Person\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
            assertEquals(200, res.getStatus(), res.getContentAsString());
            recoveryCode = json.readTree(res.getContentAsString()).get("recoveryCode").asString();
            return this;
        }

        Person signIn(String password, int expected) throws Exception {
            assertEquals(expected, account("sign-in", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}").getStatus());
            return this;
        }

        /** The same person on another device. */
        Person elsewhere() {
            return new Device(this);
        }

        MockHttpServletResponse account(String what, String body) throws Exception {
            return send(post("/api/account/" + what).contentType("application/json").content(body));
        }

        MockHttpServletResponse send(AbstractMockHttpServletRequestBuilder<?> req) throws Exception {
            var res = mvc.perform(prepare(req)).andReturn().getResponse();
            Cookie fresh = res.getCookie("snapfind");
            if (fresh != null) cookie = fresh.getMaxAge() == 0 ? null : fresh;
            return res;
        }

        AbstractMockHttpServletRequestBuilder<?> prepare(AbstractMockHttpServletRequestBuilder<?> req) {
            if (cookie != null) req.cookie(cookie);
            if (demo) req.cookie(new Cookie("snapfind-demo", "1"));
            RequestPostProcessor from = r -> {
                r.setRemoteAddr(address);
                r.setServerName("snaps.example");
                r.setSecure(true);
                return r;
            };
            return req.with(from).header("X-SnapFind", "1");
        }

        int status(AbstractMockHttpServletRequestBuilder<?> req) throws Exception {
            return send(req).getStatus();
        }

        String read(String path) throws Exception {
            var res = send(get(path));
            assertEquals(200, res.getStatus(), path);
            return res.getContentAsString();
        }

        Snap add(String name, String text) throws Exception {
            var res = send(multipart("/api/snaps").file(new MockMultipartFile("files", name, null, text.getBytes())));
            var first = json.readTree(res.getContentAsString()).get(0);
            assertEquals("ADDED", first.get("outcome").asString(), first.toString());
            String id = first.get("id").asString();
            for (int i = 0; i < 120 && stored(this, id).status == Snap.Status.WAITING; i++) Thread.sleep(100);
            return stored(this, id);
        }
    }

    class Device extends Person {
        private final Person owner;

        Device(Person owner) {
            this.owner = owner;
        }

        @Override
        Person owner() {
            return owner;
        }

        @Override
        Person signIn(String password, int expected) throws Exception {
            assertEquals(expected, account("sign-in", "{\"email\":\"" + owner.email + "\",\"password\":\"" + password + "\"}").getStatus());
            return this;
        }
    }

    private static AbstractMockHttpServletRequestBuilder<?> jsonTo(HttpMethod method, String path, String body) {
        return request(method, path).contentType("application/json").content(body);
    }

    // ---- Keeping people apart

    @Test
    void nobodySeesSomeoneElsesThings() throws Exception {
        Person asha = new Person().join(), ravi = new Person().join();
        Snap secret = asha.add("walrus.txt", "Walrus harbour payment receipt total paid Rs 4200 to the walrus aquarium on 12 March 2031");
        asha.status(jsonTo(HttpMethod.PATCH, "/api/snaps/" + secret.id, "{\"tags\":[\"private\"],\"amount\":4200,\"kind\":\"RECEIPT\",\"mentionedDate\":\"2031-03-12\"}"));
        asha.status(jsonTo(HttpMethod.POST, "/api/budget", "{\"amount\":9000}"));
        ravi.add("other.txt", "Walrus harbour payment receipt total paid Rs 99 to the walrus museum on 14 March 2031");

        // The owner sees it everywhere
        assertTrue(asha.read("/api/search?q=aquarium").contains(secret.id));
        assertTrue(asha.read("/api/money").contains(secret.id) && asha.read("/api/money").contains("9000"));
        assertTrue(asha.read("/api/upcoming").contains(secret.id));
        assertTrue(asha.read("/api/tags").contains("private"));

        // Nobody else does, by any route
        for (String path : List.of("/api/search?q=aquarium", "/api/search?q=walrus", "/api/search", "/api/search?tag=private", "/api/search?starred=true", "/api/search?trashed=true",
                "/api/search?kind=RECEIPT", "/api/money", "/api/upcoming", "/api/tags", "/api/lookalikes", "/api/unfinished")) {
            String seen = ravi.read(path);
            assertFalse(seen.contains(secret.id) || seen.contains("aquarium") || seen.contains("private") || seen.contains("9000"), path);
        }
        assertEquals(1, json.readTree(ravi.read("/api/search?q=walrus")).get("total").asInt());
        assertEquals(1, json.readTree(ravi.read("/api/status")).get("total").asInt());

        // Even knowing the id gets nothing, and it looks the same as an id that never existed
        String missing = ravi.send(get("/api/snaps/" + UUID.randomUUID())).getContentAsString();
        for (String path : List.of("/api/snaps/", "/api/files/", "/api/thumbs/")) {
            var res = ravi.send(get(path + secret.id));
            assertEquals(404, res.getStatus(), path);
            assertEquals(missing, res.getContentAsString());
        }
        assertEquals(404, ravi.status(jsonTo(HttpMethod.PATCH, "/api/snaps/" + secret.id, "{\"name\":\"mine now\"}")));
        assertEquals(404, ravi.status(post("/api/snaps/" + secret.id + "/retry")));
        assertEquals(404, ravi.status(delete("/api/snaps/" + secret.id)));
        assertEquals("0", ravi.send(jsonTo(HttpMethod.POST, "/api/snaps/many", "{\"ids\":[\"" + secret.id + "\"],\"changes\":{\"trashed\":true}}")).getContentAsString());
        assertEquals(400, ravi.status(jsonTo(HttpMethod.POST, "/api/pdf", "[\"" + secret.id + "\"]")));

        // Two snaps that share words, but "similar" stays within one library
        ravi.add("third.txt", "Walrus harbour payment receipt for the walrus museum shop");
        String mine = json.readTree(ravi.read("/api/search?q=shop")).get("snaps").get(0).get("id").asString();
        assertFalse(ravi.read("/api/snaps/" + mine).contains(secret.id));

        Snap after = stored(asha, secret.id);
        assertFalse(after.trashed);
        assertEquals("walrus.txt", after.name);
    }

    @Test
    void theSameFileCanBelongToTwoPeople() throws Exception {
        Person a = new Person().join(), b = new Person().join();
        Snap one = a.add("same.txt", "identical ocelot file"), two = b.add("same.txt", "identical ocelot file");
        assertNotEquals(one.id, two.id);
        a.status(jsonTo(HttpMethod.PATCH, "/api/snaps/" + one.id, "{\"trashed\":true}"));
        assertEquals(200, a.status(delete("/api/snaps/" + one.id)));
        assertEquals("identical ocelot file", b.read("/api/files/" + two.id));
    }

    @Test
    void aBackupHoldsOnlyYourOwnAndCantClaimToBeSomeoneElse() throws Exception {
        Person a = new Person().join(), b = new Person().join();
        Snap mine = a.add("puffin.txt", "puffin colony notes");
        b.add("heron.txt", "heron colony notes");
        byte[] zip = a.send(get("/api/backup")).getContentAsByteArray();
        String list = first(zip);
        assertTrue(list.contains("puffin") && !list.contains("heron") && !list.contains("owner"), list);

        // An edited backup that names another owner, with odd details inside
        String forged = list.replace("\"id\":\"" + mine.id + "\"", "\"id\":\"" + mine.id + "\",\"owner\":\"" + mine.owner + "\"")
                .replace("\"details\":\"{", "\"details\":\"{\\\"links\\\":[\\\"javascript:alert(1)\\\",\\\"https://fine.example\\\"],\\\"x\\\":1,");
        forged = forged.replaceFirst("\\\\\"links\\\\\":\\[],", "");
        byte[] edited = zip(forged, "files/" + mine.id, "puffin colony notes".getBytes());
        var res = b.send(post("/api/restore").contentType("application/zip").content(edited));
        assertEquals("{\"added\":1,\"already\":0}", res.getContentAsString());
        assertEquals(1L, Current.get(mine.owner, () -> snaps.count()));
        assertEquals(2, json.readTree(b.read("/api/status")).get("total").asInt());
        Snap copied = Current.get(ownerOf(b), () -> snaps.findAll()).stream()
                .filter(s -> s.name.equals("puffin.txt")).findFirst().orElseThrow();
        assertFalse(copied.details.contains("javascript"), copied.details);
        assertTrue(copied.details.contains("https://fine.example"), copied.details);
    }

    private Snap stored(Person p, String id) {
        return Current.get(ownerOf(p), () -> snaps.findById(id).orElseThrow());
    }

    private String ownerOf(Person p) {
        return db.queryForObject("select id from account where email = ?", String.class, p.owner().email);
    }

    private static String first(byte[] zip) throws Exception {
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            in.getNextEntry();
            return new String(in.readAllBytes());
        }
    }

    private static byte[] zip(String list, String name, byte[] content) throws Exception {
        var out = new ByteArrayOutputStream();
        try (var z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry("snapfind.json"));
            z.write(list.getBytes());
            z.putNextEntry(new ZipEntry(name));
            z.write(content);
        }
        return out.toByteArray();
    }

    /** Not just rows with a name on them: separate files on disk. */
    @Test
    void everyoneHasADatabaseOfTheirOwn() throws Exception {
        Person a = new Person().join(), b = new Person().join();
        Snap one = a.add("one.txt", "quokka island notes"), two = b.add("two.txt", "narwhal bay notes");
        for (Snap s : List.of(one, two)) {
            Path home = dir.resolve("people").resolve(s.owner);
            assertTrue(Files.exists(home.resolve("db/snapfind.mv.db")) && Files.exists(home.resolve("files").resolve(s.id)) && Files.isDirectory(home.resolve("index")));
            // Asking for everything, with no mention of whose, still only gives that person's
            assertEquals(List.of(s.id), Current.get(s.owner, () -> snaps.findAll()).stream().map(x -> x.id).toList());
        }
        assertEquals(0, db.queryForObject("select count(*) from information_schema.tables where table_name in ('SNAP', 'SNAP_TAGS', 'PREFERENCE')", Integer.class));
        assertThrows(Exception.class, () -> snaps.count(), "with nobody logged in there is no library to open");
        for (String odd : List.of("local", "../db", "", "0".repeat(31), "f".repeat(32))) assertThrows(Exception.class, () -> Current.get(odd, () -> snaps.count()), odd);
    }

    // ---- The demo

    @Test
    void anyoneCanLookAtTheDemoButOnlyLook() throws Exception {
        Person visitor = new Person();
        visitor.demo = true;
        for (int i = 0; i < 240 && json.readTree(visitor.read("/api/status")).get("waiting").asInt() > 0; i++) Thread.sleep(250);
        var status = json.readTree(visitor.read("/api/status"));
        assertTrue(status.get("demo").asBoolean() && status.get("allowed").asBoolean() && !status.get("signedIn").asBoolean(), status.toString());
        assertEquals(14, status.get("total").asInt());
        String id = json.readTree(visitor.read("/api/search?q=sunscreen")).get("snaps").get(0).get("id").asString();
        for (String path : List.of("/api/snaps/" + id, "/api/files/" + id, "/api/thumbs/" + id, "/api/money", "/api/tags", "/api/upcoming", "/api/lookalikes"))
            assertEquals(200, visitor.status(get(path)), path);

        // Neither a visitor nor someone with an account can change it, or use it to reach an account
        Person member = new Person().join();
        Snap mine = member.add("mine.txt", "pelican diary");
        member.demo = true;
        for (Person p : List.of(visitor, member)) {
            for (String path : List.of("/api/snaps", "/api/samples", "/api/snaps/many", "/api/budget", "/api/pdf", "/api/restore", "/api/snaps/" + id + "/retry",
                    "/api/account/delete", "/api/account/password", "/api/account/sign-out"))
                assertEquals(403, p.status(jsonTo(HttpMethod.POST, path, "{}")), path);
            assertEquals(403, p.status(jsonTo(HttpMethod.PATCH, "/api/snaps/" + id, "{\"name\":\"x\"}")));
            assertEquals(403, p.status(delete("/api/snaps/" + id)));
            for (String path : List.of("/api/backup", "/api/account", "/api/folders")) assertEquals(403, p.status(get(path)), path);
            assertEquals(404, p.status(get("/api/files/" + mine.id)), "the demo doesn't lead to a real library");
            assertEquals(0, json.readTree(p.read("/api/search?q=pelican")).get("total").asInt());
        }
        assertTrue(json.readTree(member.read("/api/status")).get("signedIn").asBoolean());

        // Back to their own, which is as they left it, and which the demo isn't part of
        member.demo = false;
        assertEquals(1, json.readTree(member.read("/api/status")).get("total").asInt());
        assertEquals(404, member.status(get("/api/files/" + id)));
        assertEquals(0, json.readTree(member.read("/api/search?q=sunscreen")).get("total").asInt());
    }

    @Test
    void switchingTheDemoOnAndOff() throws Exception {
        Person p = new Person();
        String on = p.send(jsonTo(HttpMethod.POST, "/api/demo", "{\"on\":true}")).getHeader("Set-Cookie");
        assertTrue(on.startsWith("snapfind-demo=1") && on.contains("HttpOnly") && on.contains("Secure") && on.contains("SameSite=Strict"), on);
        assertTrue(p.send(jsonTo(HttpMethod.POST, "/api/demo", "{\"on\":false}")).getHeader("Set-Cookie").contains("Max-Age=0"));
        p.join();
        var back = p.account("sign-in", "{\"email\":\"" + p.email + "\",\"password\":\"" + PASSWORD + "\"}");
        assertEquals(0, back.getCookie("snapfind-demo").getMaxAge(), "logging in leaves the demo");
    }

    // ---- Getting in

    @Test
    void everythingNeedsALogin() throws Exception {
        Person stranger = new Person();
        for (String path : List.of("/api/search", "/api/snaps/x", "/api/files/x", "/api/thumbs/x", "/api/backup", "/api/money", "/api/tags", "/api/upcoming", "/api/lookalikes",
                "/api/unfinished", "/api/account", "/api/folders", "/api/phone", "/api/anything", "/api/", "/api"))
            assertEquals(401, stranger.status(get(path)), path);
        for (String path : List.of("/api/snaps", "/api/samples", "/api/snaps/many", "/api/budget", "/api/pdf", "/api/restore", "/api/login", "/api/folders", "/api/account/sign-out",
                "/api/account/sign-out-everywhere", "/api/account/password", "/api/account/recovery-code", "/api/account/delete"))
            assertEquals(401, stranger.status(jsonTo(HttpMethod.POST, path, "{}")), path);
        assertFalse(json.readTree(stranger.read("/api/status")).get("allowed").asBoolean());
        Person member = new Person().join();
        for (String path : List.of("/%61pi/search", "/api;x/search", "//api/search", "/./api/search"))
            assertEquals(400, mvc.perform(member.prepare(get("/x")).with(r -> {
                r.setRequestURI(path);
                return r;
            })).andReturn().getResponse().getStatus(), path);
        assertNull(stranger.cookie, "a visitor who hasn't logged in gets no session");
        // Sitting at the computer doesn't count here, unlike personal mode
        mvc.perform(get("/api/search")).andExpect(status().isUnauthorized());
    }

    @Test
    void personalModesDoorsDontExistHere() throws Exception {
        Person p = new Person().join();
        for (String path : List.of("/api/folders", "/api/phone")) assertEquals(404, p.status(get(path)), path);
        assertEquals(404, p.status(jsonTo(HttpMethod.POST, "/api/login", "{\"pin\":\"1\"}")));
        assertEquals(404, p.status(jsonTo(HttpMethod.POST, "/api/folders", "{\"path\":\"C:/\"}")));
    }

    @Test
    void passwordsAndCodesAreNeverStoredOrSent() throws Exception {
        Person p = new Person().join();
        var row = db.queryForMap("select * from account where email = ?", p.email);
        assertTrue(String.valueOf(row.get("PASSWORD_HASH")).startsWith("$2a$12$"));
        assertFalse(row.values().stream().anyMatch(v -> String.valueOf(v).contains(PASSWORD) || String.valueOf(v).contains(p.recoveryCode)));
        String me = p.read("/api/account");
        assertFalse(me.contains("$2a$") || me.contains(String.valueOf(row.get("RECOVERY_HASH"))), me);
    }

    @Test
    void theCookieIsLockedDown() throws Exception {
        Person p = new Person().join();
        String header = p.account("sign-in", "{\"email\":\"" + p.email + "\",\"password\":\"" + PASSWORD + "\"}").getHeader("Set-Cookie");
        assertTrue(header.contains("HttpOnly") && header.contains("Secure") && header.contains("SameSite=Strict"), header);
    }

    @Test
    void loggingInAlwaysMakesANewSession() throws Exception {
        Person p = new Person().join();
        Cookie old = p.cookie;
        p.signIn(PASSWORD, 200);
        assertNotEquals(old.getValue(), p.cookie.getValue());
        Person thief = new Person();
        thief.cookie = old;
        assertEquals(401, thief.status(get("/api/search")));
        thief.cookie = new Cookie("snapfind", "AAAA");
        assertEquals(401, thief.status(get("/api/search")));
    }

    @Test
    void wrongEmailAndWrongPasswordLookTheSame() throws Exception {
        Person real = new Person().join(), other = new Person();
        String a = other.account("sign-in", "{\"email\":\"" + real.email + "\",\"password\":\"not the password\"}").getContentAsString();
        String b = other.account("sign-in", "{\"email\":\"nobody@example.com\",\"password\":\"not the password\"}").getContentAsString();
        assertEquals(a, b);
        assertEquals(401, other.account("sign-in", "{}").getStatus());
        assertEquals(401, other.account("sign-in", "{\"email\":\"" + real.email + "\",\"password\":\"" + "x".repeat(5000) + "\"}").getStatus());
        assertEquals(401, other.account("recover", "{\"email\":\"nobody@example.com\",\"code\":\"x\",\"password\":\"" + PASSWORD + "\"}").getStatus());
    }

    @Test
    void guessingGetsSlowedDown() throws Exception {
        Person victim = new Person().join();
        Person guesser = victim.elsewhere();
        for (int i = 0; i < 5; i++) guesser.signIn("wrong guess " + i, 401);
        guesser.signIn("wrong guess 6", 429);
        guesser.signIn(PASSWORD, 429); // the right one has to wait too
        victim.signIn(PASSWORD, 200);  // the real person, somewhere else, isn't locked out

        Person codes = new Person();
        for (int i = 0; i < 6; i++)
            assertEquals(i < 5 ? 401 : 429, codes.account("recover", "{\"email\":\"" + victim.email + "\",\"code\":\"AAAA-AAAA\",\"password\":\"" + PASSWORD + "\"}").getStatus());

        for (int i = 0; i < 6; i++)
            assertEquals(i < 5 ? 400 : 429, victim.account("password", "{\"current\":\"wrong\",\"next\":\"purple lantern 31\"}").getStatus());
    }

    @Test
    void weakPasswordsAreTurnedAway() throws Exception {
        for (String weak : List.of("short", "1234567890", "aaaaaaaaaaaa", "Password123!", "qwertyuiop", "abcdefghijkl", "Test Person 1", "weakone-2024", "x".repeat(80))) {
            Person p = new Person();
            assertEquals(400, p.account("sign-up", "{\"name\":\"Test Person\",\"email\":\"weakone@example.com\",\"password\":\"" + weak + "\"}").getStatus(), weak);
            assertNull(p.cookie);
        }
        for (String bad : List.of("", "no-at-sign", "a@b", "a b@example.com", "<x>@example.com", "a@example.com\\nBcc: x@y.com"))
            assertEquals(400, new Person().account("sign-up", "{\"name\":\"A\",\"email\":\"" + bad + "\",\"password\":\"" + PASSWORD + "\"}").getStatus(), bad);
    }

    @Test
    void oneAccountPerEmail() throws Exception {
        Person p = new Person().join();
        assertEquals(400, new Person().account("sign-up", "{\"name\":\"B\",\"email\":\" " + p.email.toUpperCase() + " \",\"password\":\"" + PASSWORD + "\"}").getStatus());
    }

    // ---- Getting out

    @Test
    void loggingOutWorksEverywhereItShould() throws Exception {
        Person laptop = new Person().join();
        Person phone = laptop.elsewhere().signIn(PASSWORD, 200);
        Person tablet = laptop.elsewhere().signIn(PASSWORD, 200);
        assertEquals(3, json.readTree(laptop.read("/api/account")).get("devices").asInt());

        Cookie before = phone.cookie;
        assertEquals(204, phone.account("sign-out", "").getStatus());
        phone.cookie = before;
        assertEquals(401, phone.status(get("/api/search")));
        assertEquals(200, tablet.status(get("/api/search")));

        // A new password logs the other devices out, but not this one
        assertEquals(200, laptop.account("password", "{\"current\":\"" + PASSWORD + "\",\"next\":\"purple lantern 31\"}").getStatus());
        assertEquals(200, laptop.status(get("/api/search")));
        assertEquals(401, tablet.status(get("/api/search")));
        tablet.signIn(PASSWORD, 401);
        tablet.signIn("purple lantern 31", 200);

        before = laptop.cookie;
        assertEquals(204, laptop.account("sign-out-everywhere", "").getStatus());
        laptop.cookie = before;
        assertEquals(401, laptop.status(get("/api/search")));
        assertEquals(401, tablet.status(get("/api/search")));
    }

    @Test
    void aSessionFromAnOldVersionIsRefusedEvenIfItsRowSurvives() throws Exception {
        Person p = new Person().join();
        db.update("update account set session_version = session_version + 1 where email = ?", p.email);
        assertEquals(401, p.status(get("/api/search")));
    }

    @Test
    void aRecoveryCodeWorksOnce() throws Exception {
        Person p = new Person().join();
        Person thief = p.elsewhere().signIn(PASSWORD, 200);
        Person back = new Person();
        String body = "{\"email\":\"" + p.email + "\",\"code\":\"" + p.recoveryCode.toLowerCase().replace("-", " ") + "\",\"password\":\"purple lantern 31\"}";
        var res = back.account("recover", body);
        assertEquals(200, res.getStatus(), res.getContentAsString());
        assertEquals(200, back.status(get("/api/search")));
        assertEquals(401, thief.status(get("/api/search")));
        assertEquals(401, new Person().account("recover", body).getStatus());
        p.signIn(PASSWORD, 401);
    }

    @Test
    void deletingAnAccountLeavesNothingBehind() throws Exception {
        Person p = new Person().join(), other = new Person().join();
        Snap s = p.add("gone.txt", "ephemeral mongoose"), kept = other.add("kept.txt", "lasting mongoose");
        p.status(jsonTo(HttpMethod.POST, "/api/budget", "{\"amount\":100}"));
        String id = s.owner;
        Cookie before = p.cookie;
        assertEquals(400, p.account("delete", "{\"password\":\"wrong\"}").getStatus());
        assertEquals(204, p.account("delete", "{\"password\":\"" + PASSWORD + "\"}").getStatus());
        p.cookie = before;
        assertEquals(401, p.status(get("/api/search")));
        p.signIn(PASSWORD, 401);
        assertFalse(Files.exists(dir.resolve("people").resolve(id)), "the whole folder goes");
        assertThrows(Exception.class, () -> Current.get(id, () -> snaps.count()), "and nothing brings it back");
        assertEquals(0, db.queryForObject("select count(*) from spring_session where principal_name = ?", Integer.class, id));
        assertEquals("lasting mongoose", other.read("/api/files/" + kept.id));
    }

    // ---- Other websites, and things that are too big

    @Test
    void otherWebsitesCantActForYou() throws Exception {
        Person p = new Person().join();
        var noHeader = post("/api/samples").cookie(p.cookie).secure(true);
        mvc.perform(noHeader).andExpect(status().isForbidden());
        for (String site : List.of("cross-site", "same-site"))
            assertEquals(403, p.status(get("/api/backup").header("Sec-Fetch-Site", site)), site);
        assertEquals(403, p.status(jsonTo(HttpMethod.POST, "/api/budget", "{}").header("Sec-Fetch-Site", "cross-site")));
        assertEquals(200, p.status(get("/api/search").header("Sec-Fetch-Site", "same-origin")));
        var res = p.send(get("/api/search").header("Origin", "http://localhost"));
        assertNull(res.getHeader("Access-Control-Allow-Origin"));
        var asked = p.send(get("/api/status").header("Origin", "http://localhost"));
        assertEquals("http://localhost", asked.getHeader("Access-Control-Allow-Origin"));
        assertNull(asked.getHeader("Access-Control-Allow-Credentials"));
    }

    @Test
    void accountsNeedAnEncryptedConnection() throws Exception {
        RequestPostProcessor plain = r -> {
            r.setRemoteAddr("192.168.1.9");
            r.setServerName("192.168.1.5");
            return r;
        };
        mvc.perform(post("/api/account/sign-in").with(plain).header("X-SnapFind", "1").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message", containsString("https://")));
        mvc.perform(get("/api/status").with(plain)).andExpect(jsonPath("$.safe", is(false)));
    }

    @Test
    void pagesCarryTheSafetyHeaders() throws Exception {
        var res = new Person().send(get("/api/status"));
        assertTrue(res.getHeader("Content-Security-Policy").contains("script-src 'self'"));
        assertTrue(res.getHeader("Strict-Transport-Security").contains("max-age=31536000"));
        assertEquals("nosniff", res.getHeader("X-Content-Type-Options"));
        assertEquals("DENY", res.getHeader("X-Frame-Options"));
        assertEquals("no-referrer", res.getHeader("Referrer-Policy"));
        assertTrue(res.getHeader("Cache-Control").contains("no-store"));
        Person p = new Person().join();
        String cache = p.send(get("/api/files/" + p.add("c.txt", "cache check").id)).getHeader("Cache-Control");
        assertTrue(cache.contains("no-cache") && cache.contains("private") && !cache.contains("max-age"), cache);
    }

    @Test
    void thereAreLimits() throws Exception {
        Person p = new Person().join();
        assertEquals(413, p.account("sign-in", "{\"email\":\"" + "x".repeat(20_000) + "\"}").getStatus());
        assertEquals(413, p.status(jsonTo(HttpMethod.POST, "/api/budget", " ".repeat(1_100_000))));
        p.add("first.txt", "a".repeat(600_000));
        var res = p.send(multipart("/api/snaps").file(new MockMultipartFile("files", "second.txt", null, "b".repeat(600_000).getBytes())));
        assertTrue(res.getContentAsString().contains("REJECTED") && res.getContentAsString().contains("1 MB"), res.getContentAsString());
        for (String amount : List.of("1e999999999", "-5", "1e-999999999", "\"1e999999999\"", "99999999999"))
            assertEquals(400, p.status(jsonTo(HttpMethod.POST, "/api/budget", "{\"amount\":" + amount + "}")), amount);
    }

    /** A small zip that unpacks into gigabytes. */
    @Test
    void aZipBombIsStopped() throws Exception {
        Person p = new Person().join();
        var out = new ByteArrayOutputStream();
        try (var z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry("snapfind.json"));
            z.write("{\"version\":1,\"snaps\":[]}".getBytes());
            z.putNextEntry(new ZipEntry("huge"));
            byte[] zeros = new byte[1 << 20];
            for (int i = 0; i < 64; i++) z.write(zeros);
        }
        var res = p.send(post("/api/restore").contentType("application/zip").content(out.toByteArray()));
        assertEquals(400, res.getStatus());
        assertTrue(res.getContentAsString().contains("too big"));
    }

    @Test
    void errorsDontLeakInternals() throws Exception {
        Person p = new Person().join();
        Snap s = p.add("e.txt", "error check");
        for (String body : List.of("{\"kind\":\"NOPE\"}", "{\"owner\":\"x\"}", "{\"id\":\"x\"}", "{\"amount\":\"abc\"}", "{\"mentionedDate\":\"soon\"}", "not json")) {
            var res = p.send(jsonTo(HttpMethod.PATCH, "/api/snaps/" + s.id, body));
            assertEquals(400, res.getStatus(), body);
            assertFalse(res.getContentAsString().contains("snapfind.") || res.getContentAsString().contains("Exception"), res.getContentAsString());
        }
    }
}
