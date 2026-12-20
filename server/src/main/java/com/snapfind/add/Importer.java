package com.snapfind.add;

import com.snapfind.config.AppSettings;
import com.snapfind.read.FileReader;
import com.snapfind.read.Pictures;
import com.snapfind.read.QrCodes;
import com.snapfind.read.ReadResult;
import com.snapfind.search.SnapIndex;
import com.snapfind.snap.*;
import com.snapfind.store.Current;
import com.snapfind.store.Keeper;
import com.snapfind.store.LibraryDatabases;
import com.snapfind.store.Place;
import com.snapfind.understand.Classifier;
import com.snapfind.understand.Extractor;
import com.snapfind.understand.Found;
import jakarta.annotation.PreDestroy;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Takes in files, then reads and indexes them in the background.
 * First comes a quick read, so people in a hurry can search. Once nothing new has come for a while, a full read fills in the rest.
 */
@Service
public class Importer {
    public enum Outcome { ADDED, DUPLICATE, REJECTED }

    public record Added(String name, Outcome outcome, String id, String problem) {}

    private static final Logger log = LoggerFactory.getLogger(Importer.class);
    private static final int MAX_TEXT = 500_000;

    private final Place place;
    private final LibraryDatabases databases;
    private final Keeper keeper;
    private final SnapRepository snaps;
    private final ForgottenFileRepository forgotten;
    private final SnapIndex index;
    private final FileReader reader;
    private final Classifier classifier;
    private final Extractor extractor;
    private final JsonMapper json;
    private final Allowance allowance;
    // Reading text keeps a processor core busy, so use half the cores and leave the rest for you
    private static final int WORKERS = Math.clamp(Runtime.getRuntime().availableProcessors() / 2, 1, 6);
    private final ExecutorService workers = new ThreadPoolExecutor(WORKERS, WORKERS, 0, TimeUnit.SECONDS, new PriorityBlockingQueue<>(),
            Thread.ofPlatform().name("reader-", 1).daemon().factory());
    private final ScheduledExecutorService later = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("later").daemon().factory());
    private final AtomicLong turns = new AtomicLong();
    private final AtomicInteger urgent = new AtomicInteger();
    private final long patience;
    private volatile long lastUrgent = System.nanoTime();

    /** Quick reads go before full ones, and otherwise it's first come, first served. */
    private record Job(boolean full, long turn, Runnable work) implements Runnable, Comparable<Job> {
        @Override
        public void run() {
            work.run();
        }

        @Override
        public int compareTo(Job o) {
            return full != o.full ? Boolean.compare(full, o.full) : Long.compare(turn, o.turn);
        }
    }

    public Importer(Place place, LibraryDatabases databases, Keeper keeper, SnapRepository snaps, ForgottenFileRepository forgotten, SnapIndex index,
                    FileReader reader, Classifier classifier, Extractor extractor, JsonMapper json,
                    Allowance allowance, AppSettings settings) {
        this.place = place;
        this.databases = databases;
        this.keeper = keeper;
        this.snaps = snaps;
        this.forgotten = forgotten;
        this.index = index;
        this.reader = reader;
        this.classifier = classifier;
        this.extractor = extractor;
        this.json = json;
        this.allowance = allowance;
        this.patience = settings.prepare() ? 0 : settings.fullReadAfter().toNanos();
    }

    /** Files from a watched folder: same as adding, but skips anything the user deleted before. */
    public void addFromFolder(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        if (!Current.get(Snap.LOCAL, () -> forgotten.existsById(sha256(bytes))))
            add(Snap.LOCAL, file.getFileName().toString(), bytes, Files.getLastModifiedTime(file).toInstant(), Set.of());
    }

    public synchronized Added add(String owner, String fileName, byte[] bytes, Instant takenAt, Set<String> tags) throws IOException {
        return Current.get(owner, () -> addTo(owner, fileName, bytes, takenAt, tags));
    }

    private Added addTo(String owner, String fileName, byte[] bytes, Instant takenAt, Set<String> tags) throws IOException {
        String name = fileName == null || fileName.isBlank() ? "Untitled" : fileName.replaceAll("^.*[/\\\\]", "");
        if (name.length() > 200) name = name.substring(0, 200);
        String type = typeOf(bytes, name);
        if (type == null) return new Added(name, Outcome.REJECTED, null, "SnapFind can read images, PDFs and text files");
        String hash = sha256(bytes);
        Optional<Snap> same = snaps.findByOwnerAndSha256(owner, hash);
        if (same.isPresent()) return new Added(name, Outcome.DUPLICATE, same.get().id, null);
        String problem = allowance.problem(owner, bytes.length);
        if (problem != null) return new Added(name, Outcome.REJECTED, null, problem);

        Snap s = new Snap();
        s.id = UUID.randomUUID().toString();
        s.owner = owner;
        s.name = name;
        s.contentType = type;
        s.sha256 = hash;
        s.size = bytes.length;
        s.takenAt = takenAt;
        s.addedAt = Instant.now();
        s.tags.addAll(tags);
        write(owner, s.id, bytes);
        snaps.save(s);
        read(s);
        return new Added(name, Outcome.ADDED, s.id, null);
    }

    /** Saves a snap from a backup, with everything already known about it. Returns null if the same file is already here. */
    public synchronized Snap restore(String owner, Snap s, byte[] bytes) throws IOException {
        return Current.get(owner, () -> restoreTo(owner, s, bytes));
    }

    private Snap restoreTo(String owner, Snap s, byte[] bytes) throws IOException {
        // A backup is a file anyone could have edited, so check it like any other upload
        String type = typeOf(bytes, s.name);
        String hash = sha256(bytes);
        if (type == null || snaps.findByOwnerAndSha256(owner, hash).isPresent()) return null;
        String problem = allowance.problem(owner, bytes.length);
        if (problem != null) throw new IllegalArgumentException(problem);
        s.owner = owner;
        s.id = UUID.randomUUID().toString();
        s.contentType = type;
        s.sha256 = hash;
        s.size = bytes.length;
        write(owner, s.id, bytes);
        Snap saved = snaps.save(s);
        if (saved.status == Snap.Status.WAITING) read(saved);
        else if (Boolean.TRUE.equals(saved.quick)) readFullyLater(owner, saved.id);
        return saved;
    }

    private void write(String owner, String id, byte[] bytes) throws IOException {
        Path file = place.file(owner, id);
        Files.write(file, bytes);
        keeper.added(owner, file);
    }

    public void retry(Snap s) {
        s.status = Snap.Status.WAITING;
        s.problem = null;
        Current.in(s.owner, () -> snaps.save(s));
        read(s);
    }

    private void read(Snap s) {
        String owner = s.owner, id = s.id;
        urgent.incrementAndGet();
        workers.execute(new Job(false, turns.incrementAndGet(), () -> {
            try {
                Current.in(owner, () -> process(owner, id));
            } finally {
                lastUrgent = System.nanoTime();
                urgent.decrementAndGet();
            }
        }));
    }

    private void readFullyLater(String owner, String id) {
        // Never straight away, or those giving way to a quick read would keep the processor busy asking
        long wait = Math.max(TimeUnit.MILLISECONDS.toNanos(250), patience - (System.nanoTime() - lastUrgent));
        later.schedule(() -> workers.execute(new Job(true, turns.incrementAndGet(), () -> {
            if (urgent.get() > 0 || System.nanoTime() - lastUrgent < patience) readFullyLater(owner, id);
            else Current.in(owner, () -> processFully(owner, id));
        })), wait, TimeUnit.NANOSECONDS);
    }

    /** Picks up anything left half-done when the app last closed. */
    public void resume(String owner) {
        Current.in(owner, () -> {
            snaps.findByStatus(Snap.Status.WAITING).forEach(this::read);
            snaps.findByQuickTrue().stream().filter(s -> s.status == Snap.Status.READY).forEach(s -> readFullyLater(owner, s.id));
        });
    }

    private void process(String owner, String id) {
        try {
            Snap before = snaps.findById(id).orElse(null);
            if (before == null) return;
            ReadResult read = reader.readQuickly(keeper.need(owner, place.file(owner, id)), before.contentType);
            boolean more = !before.contentType.equals("text/plain");
            List<String> codes = read.picture() == null ? List.of() : QrCodes.read(read.picture());
            Meaning m = understand(read.text(), codes, before);
            BufferedImage small = read.picture() == null ? null : Pictures.thumbnail(read.picture());
            Long fingerprint = read.picture() == null ? null : Pictures.fingerprint(read.picture());
            String words = json.writeValueAsString(read.words());

            save(id, s -> {
                if (small != null) {
                    ImageIO.write(small, "jpg", place.thumb(owner, id).toFile());
                    keeper.added(owner, place.thumb(owner, id));
                }
                s.text = m.text();
                s.words = words;
                s.details = m.details();
                s.kind = m.kind().kind();
                s.kindReason = m.kind().reason();
                s.amount = m.found().amount();
                s.mentionedDate = m.found().date();
                s.sensitive = m.sensitive();
                if (read.picture() != null) {
                    s.width = read.picture().getWidth();
                    s.height = read.picture().getHeight();
                    s.fingerprint = fingerprint;
                }
                s.status = Snap.Status.READY;
                s.quick = more;
            });
            if (more) readFullyLater(owner, id);
        } catch (Exception | LinkageError | OutOfMemoryError e) { // one huge file shouldn't stop the rest
            log.warn("Could not read snap {}", id, e);
            try {
                save(id, s -> { // still findable by name
                    s.status = Snap.Status.FAILED;
                    s.problem = e instanceof IOException && e.getMessage() != null && e.getMessage().startsWith("This ")
                            ? e.getMessage() : "This file couldn't be read. It may be damaged or locked with a password.";
                });
            } catch (Exception again) {
                log.warn("Could not save snap {}", id, again);
            }
        }
    }

    /** The second, slower read. The snap can already be found, so if this goes wrong it stays as it is. */
    private void processFully(String owner, String id) {
        try {
            Snap before = snaps.findById(id).orElse(null);
            if (before == null || before.status != Snap.Status.READY || !Boolean.TRUE.equals(before.quick)) return;
            ReadResult read = reader.readFully(keeper.need(owner, place.file(owner, id)), before.contentType, () -> urgent.get() > 0);
            List<String> codes = read.picture() == null ? List.of() : QrCodes.read(read.picture());
            Meaning m = understand(read.text(), codes, before);
            Meaning old = understand(before.text.split("\n\nQR code: ", 2)[0], codes, before);
            String words = json.writeValueAsString(read.words());
            save(id, s -> {
                s.text = m.text();
                s.words = words;
                s.details = m.details();
                // Anything that isn't what the quick read said was changed by hand, so leave it
                if (s.kind == old.kind().kind() && Objects.equals(s.kindReason, old.kind().reason())) {
                    s.kind = m.kind().kind();
                    s.kindReason = m.kind().reason();
                }
                if (same(s.amount, old.found().amount())) s.amount = m.found().amount();
                if (Objects.equals(s.mentionedDate, old.found().date())) s.mentionedDate = m.found().date();
                if (s.sensitive == old.sensitive()) s.sensitive = m.sensitive();
                s.quick = false;
            });
        } catch (FileReader.GaveWay e) {
            readFullyLater(owner, id);
        } catch (Exception | LinkageError | OutOfMemoryError e) {
            log.warn("Could not read snap {} in full", id, e);
            try {
                save(id, s -> s.quick = false);
            } catch (Exception again) {
                log.warn("Could not save snap {}", id, again);
            }
        }
    }

    private static boolean same(BigDecimal a, BigDecimal b) {
        return a == null || b == null ? a == b : a.compareTo(b) == 0;
    }

    private record Meaning(String text, Classifier.Result kind, Found found, String details, boolean sensitive) {}

    private Meaning understand(String all, List<String> codes, Snap s) {
        String text = all.length() > MAX_TEXT ? all.substring(0, MAX_TEXT) : all;
        Found found = extractor.extract(text, s.takenAt.atZone(ZoneId.systemDefault()).toLocalDate());
        // What a QR code says is part of the text, so it can be searched
        return new Meaning(codes.isEmpty() ? text : text + "\n\nQR code: " + String.join("\nQR code: ", codes), classifier.classify(text), found,
                json.writeValueAsString(found.details().withCodes(codes)), found.sensitive() || codes.stream().anyMatch(QrCodes::isPrivate));
    }

    private interface Change {
        void apply(Snap s) throws IOException;
    }

    /** Looks the snap up again first, since it may have been edited while it was being read. A deleted one stays deleted. */
    private synchronized void save(String id, Change change) throws IOException {
        Snap s = snaps.findById(id).orElse(null);
        if (s == null) return;
        change.apply(s);
        index.put(s); // before it's marked as read, so "ready" always means it can be found
        snaps.save(s);
        keeper.changed(s.owner);
    }

    public synchronized void deleteForever(Snap s) throws IOException {
        Current.in(s.owner, () -> {
            if (s.owner.equals(Snap.LOCAL)) forgotten.save(new ForgottenFile(s.sha256)); // only personal mode watches folders
            snaps.delete(s);
        });
        index.remove(s.owner, s.id);
        for (Path f : List.of(place.file(s.owner, s.id), place.thumb(s.owner, s.id))) {
            Files.deleteIfExists(f);
            keeper.removed(s.owner, f);
        }
    }

    /** For when an account is deleted. Its whole folder goes, so nothing can be missed. */
    public synchronized void deleteLibrary(String owner) throws IOException {
        index.close(owner);
        databases.delete(owner);
        keeper.gone(owner);
    }

    /** Looks at the contents, not the file extension, because extensions can lie. */
    private static String typeOf(byte[] b, String name) throws IOException {
        if (b.length > 4 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F') return "application/pdf";
        try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(b))) {
            var readers = ImageIO.getImageReaders(in);
            if (readers.hasNext()) {
                return switch (readers.next().getFormatName().toLowerCase()) {
                    case "png" -> "image/png";
                    case "jpeg", "jpg" -> "image/jpeg";
                    case "gif" -> "image/gif";
                    case "bmp" -> "image/bmp";
                    case "webp" -> "image/webp";
                    default -> null;
                };
            }
        }
        if (b.length == 0 || !name.toLowerCase().matches(".*\\.(txt|md|log|csv|java|py|js|sql)")) return null;
        try {
            StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b));
            return "text/plain";
        } catch (CharacterCodingException notText) {
            return null;
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @PreDestroy
    void stop() {
        later.shutdownNow();
        workers.shutdownNow();
    }
}
