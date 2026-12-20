package com.snapfind;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.snapfind.add.Samples;
import com.snapfind.read.QrCodes;
import com.snapfind.snap.Snap;
import com.snapfind.snap.SnapRepository;
import com.snapfind.store.Current;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Runs the real thing: draws sample screenshots, reads them with OCR, and searches them. */
@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WholeAppTest {
    static final Path dir = Path.of("target", "test-data", String.valueOf(System.nanoTime()));
    @Autowired MockMvc mvc;
    @Autowired Samples samples;
    @Autowired com.snapfind.add.Importer importer;
    @Autowired SnapRepository snaps;

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry r) {
        r.add("snapfind.data-dir", () -> dir.toAbsolutePath().toString().replace('\\', '/'));
        r.add("snapfind.pin", () -> "482913");
        r.add("snapfind.full-read-after", () -> "0s");
    }

    @BeforeAll
    void readSamples() throws Exception {
        samples.add(Snap.LOCAL);
        for (int i = 0; i < 240 && Current.get(Snap.LOCAL, () -> snaps.countByStatus(Snap.Status.WAITING) + snaps.countByQuickTrue()) > 0; i++) Thread.sleep(250);
        all().stream().sorted(java.util.Comparator.comparing(s -> s.name)).forEach(s -> System.out.printf("%-26s %-9s %-9s %-8s %-11s private=%s%n",
                s.name, s.status, s.kind, s.amount, s.mentionedDate, s.sensitive));
        assertTrue(all().stream().allMatch(s -> s.status == Snap.Status.READY));
    }

    private java.util.List<Snap> all() {
        return Current.get(Snap.LOCAL, () -> snaps.findAll());
    }

    private static RequestPostProcessor from(String address, String host) {
        return r -> {
            r.setRemoteAddr(address);
            r.setServerName(host);
            return r;
        };
    }

    private void finds(String query, String... names) throws Exception {
        mvc.perform(get("/api/search").param("q", query)).andExpect(status().isOk())
                .andExpect(jsonPath("$.snaps[*].name", containsInAnyOrder(names)));
    }

    @Test
    void findsByMeaning() throws Exception {
        finds("payments above 5000", "college-fee-payment.png");
        finds("payments under 1000", "cafe-upi.png");
        finds("null pointer", "null-pointer-error.png");
        finds("hostel address", "trip-chat.png");
        finds("photo of the hostel address", "trip-chat.png");
    }

    @Test
    void forgivesTyposAndPartWords() throws Exception {
        finds("sunscren", "trip-chat.png");
        finds("isolat", "dbms-notes.png");
    }

    @Test
    void sortsSamplesIntoTheRightKinds() {
        assertTrue(all().stream().filter(s -> s.name.contains("ticket")).allMatch(s -> s.kind.name().equals("TICKET")));
        assertTrue(all().stream().filter(s -> s.name.contains("chat")).allMatch(s -> s.kind.name().equals("CHAT")));
        assertTrue(all().stream().filter(s -> s.name.startsWith("wifi")).allMatch(s -> s.sensitive));
    }

    @Test
    void saysWhereTheMatchIs() throws Exception {
        String id = all().stream().filter(s -> s.name.startsWith("trip")).findFirst().orElseThrow().id;
        mvc.perform(get("/api/snaps/" + id).param("q", "sunscreen")).andExpect(jsonPath("$.matches", hasSize(1)))
                .andExpect(jsonPath("$.matches[0].x", allOf(greaterThan(0.0), lessThan(1.0))));
    }

    @Test
    void addsOnceAndTurnsAwayUnknownFiles() throws Exception {
        var note = new MockMultipartFile("files", "hello.txt", "text/plain", "zebra crossing".getBytes());
        var junk = new MockMultipartFile("files", "photo.png", "image/png", new byte[]{0, 1, 2, 3});
        mvc.perform(multipart("/api/snaps").file(note).file(junk).header("X-SnapFind", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].outcome", is("ADDED"))).andExpect(jsonPath("$[1].outcome", is("REJECTED")));
        mvc.perform(multipart("/api/snaps").file(note).header("X-SnapFind", "1")).andExpect(jsonPath("$[0].outcome", is("DUPLICATE")));
    }

    private Snap named(String start) {
        return all().stream().filter(s -> s.name.startsWith(start)).findFirst().orElseThrow();
    }

    private Snap addPicture(String name, byte[] bytes) throws Exception {
        mvc.perform(multipart("/api/snaps").file(new MockMultipartFile("files", name, null, bytes)).header("X-SnapFind", "1"))
                .andExpect(jsonPath("$[0].outcome", is("ADDED")));
        for (int i = 0; i < 120 && (named(name).status == Snap.Status.WAITING || Boolean.TRUE.equals(named(name).quick)); i++) Thread.sleep(250);
        return named(name);
    }

    private static byte[] encode(BufferedImage img, String type) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(img, type, out);
        return out.toByteArray();
    }

    private void forget(Snap s) throws Exception {
        mvc.perform(patch("/api/snaps/" + s.id).header("X-SnapFind", "1").contentType("application/json").content("{\"trashed\":true}")).andExpect(status().isOk());
        mvc.perform(delete("/api/snaps/" + s.id).header("X-SnapFind", "1")).andExpect(status().isOk());
    }

    @Test
    void readsQrCodes() throws Exception {
        Snap shop = addPicture("shop.png", encode(QrCodes.draw("upi://pay?pa=quokkastore@upi&am=250", 500), "png"));
        finds("quokkastore", "shop.png");
        mvc.perform(get("/api/snaps/" + shop.id)).andExpect(jsonPath("$.details.codes[0]", startsWith("upi://pay")));
        assertFalse(shop.sensitive);
        Snap router = addPicture("router.png", encode(QrCodes.draw("WIFI:S:Home;T:WPA;P:secret99;;", 500), "png"));
        assertTrue(router.sensitive);
        forget(shop);
        forget(router);
    }

    @Test
    void turnsSidewaysPhotosUpright() throws Exception {
        byte[] plain = encode(new BufferedImage(300, 100, BufferedImage.TYPE_INT_RGB), "jpg");
        byte[] note = {(byte) 0xFF, (byte) 0xE1, 0, 34, 'E', 'x', 'i', 'f', 0, 0, 'M', 'M', 0, 42, 0, 0, 0, 8,
                0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0};
        var photo = new ByteArrayOutputStream();
        photo.write(plain, 0, 2);
        photo.write(note);
        photo.write(plain, 2, plain.length - 2);
        Snap s = addPicture("photo.jpg", photo.toByteArray());
        assertEquals(100, s.width);
        assertEquals(300, s.height);
        forget(s);
    }

    @Test
    void fullReadFindsMoreAndKeepsCorrections() throws Exception {
        var img = new BufferedImage(720, 420, BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, 720, 420);
        g.setColor(java.awt.Color.BLACK);
        var font = new java.awt.Font("Nirmala UI", java.awt.Font.PLAIN, 32);
        Assumptions.assumeTrue(font.canDisplay('\u0915'), "Needs a font with Hindi letters");
        g.setFont(font);
        String[] lines = {"Walrus society meeting", "Total amount 1250 rupees", "\u0915\u0941\u0932 \u0930\u093e\u0936\u093f", "Thank you for coming"};
        for (int i = 0; i < lines.length; i++) g.drawString(lines[i], 40, 80 + i * 80);
        g.dispose();
        Snap s = addPicture("walrus.png", encode(img, "png"));
        assertEquals(Boolean.FALSE, s.quick);
        assertTrue(s.text.contains("Walrus") && s.text.contains("\u0930\u093e\u0936\u093f"), s.text);

        // As it was after the quick read, with the kind corrected by hand since
        Current.in(Snap.LOCAL, () -> {
            Snap again = snaps.findById(s.id).orElseThrow();
            again.text = "Walrus society meeting";
            again.quick = true;
            again.kind = com.snapfind.snap.Kind.CODE;
            again.kindReason = "You chose this.";
            snaps.save(again);
        });
        importer.resume(Snap.LOCAL);
        for (int i = 0; i < 120 && Boolean.TRUE.equals(named("walrus").quick); i++) Thread.sleep(250);
        assertEquals(com.snapfind.snap.Kind.CODE, named("walrus").kind);
        assertTrue(named("walrus").text.contains("Thank"));
        forget(s);
    }

    @Test
    void backsUpAndRestores() throws Exception {
        Snap note = addPicture("marmot.txt", "marmot migration notes".getBytes());
        mvc.perform(patch("/api/snaps/" + note.id).header("X-SnapFind", "1").contentType("application/json").content("{\"tags\":[\"kept\"]}")).andExpect(status().isOk());
        byte[] zip = mvc.perform(get("/api/backup")).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        var restore = post("/api/restore").header("X-SnapFind", "1").contentType("application/zip").content(zip);
        mvc.perform(restore).andExpect(jsonPath("$.added", is(0)));
        forget(note);
        finds("marmot");
        mvc.perform(restore).andExpect(jsonPath("$.added", is(1)));
        finds("marmot", "marmot.txt");
        assertTrue(named("marmot").tags.contains("kept"));
        for (byte[] bad : new byte[][]{"nope".getBytes(), java.util.Arrays.copyOf(zip, 200)})
            mvc.perform(post("/api/restore").header("X-SnapFind", "1").contentType("application/zip").content(bad)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/backup").with(from("192.168.1.9", "192.168.1.5"))).andExpect(status().isUnauthorized());
        forget(named("marmot"));
    }

    @Test
    void changesManyAndMakesAPdf() throws Exception {
        String ids = "[\"" + named("cafe").id + "\",\"" + named("grocery").id + "\"]";
        mvc.perform(post("/api/snaps/many").header("X-SnapFind", "1").contentType("application/json")
                .content("{\"ids\":" + ids + ",\"changes\":{\"starred\":true},\"addTag\":\"Shared Bills\"}")).andExpect(content().string("2"));
        mvc.perform(get("/api/search").param("tag", "shared bills").param("starred", "true")).andExpect(jsonPath("$.total", is(2)));
        byte[] pdf = mvc.perform(post("/api/pdf").header("X-SnapFind", "1").contentType("application/json").content(ids)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (var doc = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            assertEquals(2, doc.getNumberOfPages());
        }
    }

    @Test
    void remembersTheBudget() throws Exception {
        var set = post("/api/budget").header("X-SnapFind", "1").contentType("application/json");
        mvc.perform(set.content("{\"amount\":5000}")).andExpect(status().isOk());
        mvc.perform(get("/api/money")).andExpect(jsonPath("$.budget", is(5000)));
        mvc.perform(set.content("{\"amount\":-1}")).andExpect(status().isBadRequest());
        mvc.perform(set.content("{}")).andExpect(status().isOk());
        mvc.perform(get("/api/money")).andExpect(jsonPath("$.budget", nullValue()));
    }

    @Test
    void keepsStrangersOut() throws Exception {
        mvc.perform(get("/api/search").with(from("192.168.1.9", "192.168.1.5"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/search").with(from("127.0.0.1", "evil.example"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/search").header("X-Forwarded-For", "8.8.8.8")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/samples")).andExpect(status().isForbidden());
        mvc.perform(get("/api/search").param("kind", "NOPE")).andExpect(status().isBadRequest()).andExpect(content().string(not(containsString("snapfind."))));
    }

    /** The same address spelled another way used to get past the PIN. */
    @Test
    void oddlySpelledAddressesDontGetPastThePin() throws Exception {
        for (String path : new String[]{"/%61pi/search", "/%61%70%69/search", "/api;x/search", "/api%2Fsearch", "//api/search", "/./api/search", "/x/../api/search", "/api\\search"})
            mvc.perform(get(java.net.URI.create("/x")).with(from("192.168.1.9", "192.168.1.5")).with(r -> {
                r.setRequestURI(path);
                return r;
            })).andExpect(status().isBadRequest());
    }

    @Test
    void letsAPhoneInWithThePin() throws Exception {
        var phone = from("192.168.1.9", "192.168.1.5");
        mvc.perform(post("/api/login").with(phone).header("X-SnapFind", "1").contentType("application/json").content("{\"pin\":\"000000\"}"))
                .andExpect(status().isUnauthorized());
        String body = mvc.perform(post("/api/login").with(phone).header("X-SnapFind", "1").contentType("application/json").content("{\"pin\":\"482913\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = body.replaceAll(".*\"token\":\"([0-9a-f]+)\".*", "$1");
        mvc.perform(get("/api/search").with(phone).header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mvc.perform(post("/api/folders").with(phone).header("Authorization", "Bearer " + token).header("X-SnapFind", "1")
                .contentType("application/json").content("{\"path\":\"C:/\"}")).andExpect(status().isBadRequest());
    }
}
