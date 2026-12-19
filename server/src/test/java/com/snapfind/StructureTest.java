package com.snapfind;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;

/** Keeps the parts of SnapFind apart, so a later change can't quietly open a door between libraries. */
class StructureTest {
    private static final Path CODE = Path.of("src", "main", "java", "com", "snapfind");

    /** Which other parts each part may use. */
    private static final Map<String, Set<String>> MAY_USE = Map.ofEntries(
            Map.entry("common", Set.of()),
            Map.entry("config", Set.of()),
            Map.entry("snap", Set.of()),
            Map.entry("store", Set.of("common", "config", "snap")),
            Map.entry("understand", Set.of("snap")),
            Map.entry("read", Set.of("config")),
            Map.entry("search", Set.of("common", "snap", "store", "understand")),
            Map.entry("add", Set.of("config", "read", "search", "snap", "store", "understand")),
            Map.entry("library", Set.of("add", "search", "snap", "store", "understand")),
            Map.entry("export", Set.of("common", "config", "library", "read", "snap", "understand")),
            Map.entry("web", Set.of("add", "common", "config", "export", "library", "read", "search", "snap", "store", "understand")),
            Map.entry("security", Set.of("config", "store", "web")),
            Map.entry("cloud", Set.of("add", "store")),
            Map.entry("personal", Set.of("add", "config", "library", "read", "snap", "store", "web")),
            Map.entry("account", Set.of("add", "cloud", "config", "library", "security", "snap", "store", "web")));

    @Test
    void partsOnlyUseWhatTheyShould() throws IOException {
        try (var files = Files.walk(CODE)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java") && !p.getParent().equals(CODE)).toList()) {
                String part = CODE.relativize(f).getName(0).toString();
                assertTrue(MAY_USE.containsKey(part), "Say which parts " + part + " may use");
                for (String line : Files.readAllLines(f)) {
                    if (!line.startsWith("import com.snapfind.")) continue;
                    String other = line.substring("import com.snapfind.".length()).split("\\.")[0];
                    assertTrue(other.equals(part) || MAY_USE.get(part).contains(other), f.getFileName() + " shouldn't use " + other);
                }
            }
        }
    }

    /** Pages that answer people must go through Library, which checks whose snap it is. */
    @Test
    void pagesNeverReachSnapsDirectly() throws IOException {
        for (String part : List.of("web", "export"))
            try (var files = Files.walk(CODE.resolve(part))) {
                for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                    String text = Files.readString(f);
                    for (String direct : List.of("SnapRepository", "PreferenceRepository", "SnapIndex", "snap.*", "store.Current", "store.Place", "LibraryDatabases", "store.*"))
                        assertFalse(text.contains(direct), f.getFileName() + " uses " + direct + " instead of Library");
                }
            }
        try (var files = Files.walk(CODE)) {
            for (Path f : files.filter(p -> p.toString().endsWith("Controller.java")).toList())
                assertFalse(Files.readString(f).contains("Repository"), f.getFileName() + " reaches the database directly");
        }
    }

    @Test
    void refusesToStartInAnUnknownMode() {
        for (String[] args : new String[][]{{"--spring.profiles.active=acounts"}, {"--spring.profiles.active=personal,accounts"}, {"--spring.profiles.active=accounts", "--snapfind.demo=true"}}) {
            String dir = "--snapfind.data-dir=" + Path.of("target", "test-data", "mode-" + System.nanoTime()).toAbsolutePath().toString().replace('\\', '/');
            String[] all = java.util.stream.Stream.concat(java.util.Arrays.stream(args), java.util.stream.Stream.of(dir, "--server.port=0")).toArray(String[]::new);
            assertThrows(Exception.class, () -> SpringApplication.run(SnapFindApplication.class, all).close(), args[0]);
        }
    }
}
