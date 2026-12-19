package com.snapfind.export;

import com.snapfind.config.AppSettings;
import com.snapfind.library.Library;
import com.snapfind.snap.Snap;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.zip.*;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Puts one person's whole library into one zip, and adds a zip like that back in.
 * Restoring only ever adds. It never replaces or removes what's already here.
 */
@Component
public class Backup {
    public record Restored(int added, int already) {}

    record Contents(int version, String budget, List<Snap> snaps) {}

    private static final String LIST = "snapfind.json";
    private static final int MAX_FILE = 25 * 1024 * 1024;
    private static final long MB = 1024 * 1024;
    private final Library library;
    private final AppSettings settings;
    private final RestoredSnap restored;
    private final JsonMapper json;

    Backup(Library library, AppSettings settings, RestoredSnap restored, JsonMapper json) {
        this.library = library;
        this.settings = settings;
        this.restored = restored;
        this.json = json;
    }

    public void write(OutputStream out) throws IOException {
        List<Snap> all = library.all();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.setLevel(Deflater.BEST_SPEED); // pictures are already compressed
            zip.putNextEntry(new ZipEntry(LIST));
            zip.write(json.writeValueAsBytes(new Contents(1, library.budget().map(BigDecimal::toPlainString).orElse(null), all)));
            zip.closeEntry();
            for (Snap s : all) {
                put(zip, "files/" + s.id, library.file(s));
                put(zip, "thumbs/" + s.id, library.thumb(s));
            }
        }
    }

    private static void put(ZipOutputStream zip, String name, Path file) throws IOException {
        if (!Files.exists(file)) return; // deleted while the backup was being made, or has no picture
        zip.putNextEntry(new ZipEntry(name));
        Files.copy(file, zip);
        zip.closeEntry();
    }

    /** A backup is a file anyone could have edited, so nothing in it is trusted: not the sizes, and not the details. */
    public Restored read(InputStream in) throws IOException {
        Map<String, Snap> added = new HashMap<>(); // by the id it has in the backup
        List<Snap> saved = new ArrayList<>();
        int already = 0;
        Unpacker zip = new Unpacker(in, settings.restoreTotalMb() * MB);
        try {
            String entry = zip.next();
            if (entry == null || !entry.equals(LIST)) throw new IllegalArgumentException("That isn't a SnapFind backup");
            Contents contents = json.readValue(zip.read(settings.restoreListMb() * MB), Contents.class);
            if (contents.version() != 1 || contents.snaps() == null)
                throw new IllegalArgumentException("This backup is from a newer SnapFind. Update SnapFind first.");
            Map<String, Snap> listed = contents.snaps().stream().filter(s -> s != null && s.id != null)
                    .collect(Collectors.toMap(s -> s.id, Function.identity(), (a, b) -> a, HashMap::new));

            while ((entry = zip.next()) != null) {
                byte[] bytes = zip.read(MAX_FILE);
                String[] name = entry.split("/", 2);
                if (name.length < 2) continue;
                if (name[0].equals("files") && listed.containsKey(name[1])) {
                    Snap s = library.restore(restored.check(listed.remove(name[1])), bytes);
                    if (s == null) already++;
                    else {
                        added.put(name[1], s);
                        saved.add(s);
                    }
                } else if (name[0].equals("thumbs") && added.containsKey(name[1])) {
                    Path thumb = library.thumb(added.remove(name[1]));
                    if (isJpeg(bytes)) Files.write(thumb, bytes);
                }
            }
            String budget = contents.budget();
            if (budget != null && library.budget().isEmpty() && budget.matches("\\d{1,9}(\\.\\d{1,2})?")) library.setBudget(new BigDecimal(budget));
        } catch (ZipException | EOFException | JacksonException e) {
            throw new IllegalArgumentException(saved.isEmpty() ? "That backup is damaged or isn't from SnapFind"
                    : "The backup is damaged part way through. Brought back the first " + saved.size() + ".");
        } catch (IllegalArgumentException e) {
            if (saved.isEmpty()) throw e;
            throw new IllegalArgumentException(e.getMessage() + ". Brought back the first " + saved.size() + ".");
        } finally {
            // Whatever did get in should be searchable, even if the rest failed
            library.findable(saved);
        }
        return new Restored(saved.size(), already);
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 3 && b[0] == (byte) 0xFF && b[1] == (byte) 0xD8 && b[2] == (byte) 0xFF;
    }
}
