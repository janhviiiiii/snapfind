package com.snapfind.store;

import com.snapfind.config.AppSettings;
import com.snapfind.snap.Snap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Where each library lives on disk. Every library has a folder of its own, holding its own database, files and search index.
 * <pre>
 * personal mode:  data/                 the one library
 * accounts mode:  data/people/{id}/     one for each person
 *                 data/demo/            the samples anyone can look at
 *                 data/db/              logins only, nobody's snaps
 * </pre>
 */
@Component
public class Place {
    private static final Pattern PERSON = Pattern.compile("[0-9a-f]{32}");
    private final Path root;
    private final boolean personal;

    Place(AppSettings settings, Environment env) {
        root = Path.of(settings.dataDir());
        personal = !env.acceptsProfiles(Profiles.of("accounts"));
        if (env.getProperty("snapfind.cloud.on", Boolean.class, false)) {
            if (personal) throw new IllegalStateException("Cloud storage needs SNAPFIND_MODE=accounts");
            setAside();
        }
        if (personal && Files.isDirectory(people()))
            throw new IllegalStateException("This data folder belongs to a SnapFind with accounts. Start it with SNAPFIND_MODE=accounts, or use another folder.");
    }

    /** With cloud storage, the copy there is the real one. Anything already here is moved out of the way, not deleted. */
    private void setAside() {
        for (String part : List.of("db", "people")) {
            Path old = root.resolve(part);
            try {
                if (Files.isDirectory(old)) Files.move(old, root.resolve(part + "-before-" + System.currentTimeMillis()));
            } catch (IOException e) {
                throw new IllegalStateException("Couldn't move " + old + " out of the way", e);
            }
        }
    }

    /** Where logins are kept, in accounts mode. */
    public Path logins() {
        return root.resolve("db");
    }

    /** Anything that isn't a proper owner is refused, so a name can never lead outside the data folder. */
    public Path of(String owner) {
        if (personal && Snap.LOCAL.equals(owner)) return root;
        if (!personal && Snap.DEMO.equals(owner)) return root.resolve("demo");
        if (!personal && owner != null && PERSON.matcher(owner).matches()) return people().resolve(owner);
        throw new IllegalStateException("No library to open");
    }

    private Path people() {
        return root.resolve("people");
    }

    public Path file(String owner, String snapId) {
        return of(owner).resolve("files").resolve(snapId);
    }

    public Path thumb(String owner, String snapId) {
        return of(owner).resolve("thumbs").resolve(snapId + ".jpg");
    }

    public Path index(String owner) {
        return of(owner).resolve("index");
    }

    Path database(String owner) {
        return of(owner).resolve("db").resolve("snapfind");
    }

    /** Every library there is. Personal mode always has its one. */
    public List<String> owners() {
        if (personal) return List.of(Snap.LOCAL);
        List<String> out = new ArrayList<>(everyone());
        if (Files.isDirectory(of(Snap.DEMO))) out.add(Snap.DEMO);
        return out;
    }

    private List<String> everyone() {
        Path people = people();
        if (!Files.isDirectory(people)) return List.of();
        try (var all = Files.list(people)) {
            return all.map(p -> p.getFileName().toString()).filter(n -> PERSON.matcher(n).matches()).sorted().toList();
        } catch (IOException e) {
            throw new IllegalStateException("Can't read " + people, e);
        }
    }
}
