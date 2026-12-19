package com.snapfind;

import static org.junit.jupiter.api.Assertions.*;

import com.snapfind.snap.Snap;
import com.snapfind.snap.SnapRepository;
import com.snapfind.store.Current;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Data from when everyone shared one database has to end up in the right hands. */
class OldLayoutTest {
    private static final String A = "a".repeat(32), B = "b".repeat(32);
    private static final String TABLES = """
            create table account (id varchar(32) primary key, email varchar(254) not null, name varchar(60) not null, password_hash varchar(100) not null,
              recovery_hash varchar(64) not null, session_version int default 1 not null, created_at timestamp with time zone not null);
            create table snap (id varchar(255) primary key, owner varchar(32) default 'local' not null, name varchar(255) not null, content_type varchar(255) not null,
              sha256 varchar(64) not null, fingerprint bigint, size bigint not null, width int not null, height int not null, status varchar(20) not null, problem varchar(255),
              kind varchar(20) not null, kind_reason varchar(500), text clob, words clob, details clob, amount numeric(38,2), mentioned_date date,
              taken_at timestamp with time zone not null, added_at timestamp with time zone not null, starred boolean not null, trashed boolean not null,
              sensitive boolean not null, note varchar(2000));
            create table snap_tags (snap_id varchar(255) not null, tags varchar(255));
            create table preference (name varchar(40) primary key, content varchar(400));
            """;

    @Test
    void everyonesThingsMoveToADatabaseOfTheirOwn() throws Exception {
        Path dir = folder();
        for (String f : List.of("db", "files", "thumbs", "index")) Files.createDirectories(dir.resolve(f));
        try (var c = DriverManager.getConnection("jdbc:h2:file:" + dir.resolve("db/snapfind"), "sa", ""); var s = c.createStatement()) {
            s.execute(TABLES);
            for (String who : List.of(A, B)) {
                char letter = who.charAt(0);
                s.execute("insert into account values ('" + who + "', '" + who + "@example.com', 'P', 'x', 'x', 1, now())");
                s.execute("insert into preference values ('budget:" + who + "', 'budget of " + letter + "')");
                for (int i = 0; i < 2; i++) {
                    String id = String.valueOf(letter).repeat(8) + "-0000-0000-0000-00000000000" + i;
                    s.execute("insert into snap (id, owner, name, content_type, sha256, size, width, height, status, kind, text, words, details, amount, taken_at, added_at, starred, trashed, sensitive, note) values ('"
                            + id + "', '" + who + "', 'n" + i + ".txt', 'text/plain', '" + i + "', 5, 0, 0, 'READY', 'NOTE', 'word" + letter + "', '[]', '{}', 12.50, now(), now(), true, false, false, 'hi')");
                    s.execute("insert into snap_tags values ('" + id + "', 'tag" + letter + "')");
                    Files.writeString(dir.resolve("files").resolve(id), "file of " + who);
                }
            }
        }
        for (int run = 0; run < 2; run++) // starting again changes nothing
            try (var app = start(dir, "accounts")) {
                for (String who : List.of(A, B)) check(app, dir, who);
                assertEquals(0, app.getBean(JdbcTemplate.class).queryForObject("select count(*) from information_schema.tables where table_name = 'SNAP'", Integer.class));
                assertFalse(Files.exists(dir.resolve("files")));
            }
    }

    private static void check(ConfigurableApplicationContext app, Path dir, String who) throws Exception {
        char letter = who.charAt(0);
        List<Snap> all = Current.get(who, () -> app.getBean(SnapRepository.class).findAll());
        assertEquals(2, all.size());
        for (Snap s : all) {
            assertEquals(who, s.owner);
            assertEquals("word" + letter, s.text);
            assertTrue(s.starred && s.tags.equals(Set.of("tag" + letter)));
            assertEquals("file of " + who, Files.readString(dir.resolve("people").resolve(who).resolve("files").resolve(s.id)));
        }
        assertEquals("budget of " + letter, Current.get(who, () -> library(app).queryForObject("select content from preference where name = 'budget'", String.class)));
    }

    @Test
    void eachModeRefusesTheOthersFolder() throws Exception {
        Path people = folder();
        try (var app = start(people, "accounts")) {
            Files.createDirectories(people.resolve("people"));
        }
        assertThrows(Exception.class, () -> start(people, "personal").close());

        Path personal = folder();
        try (var app = start(personal, "personal")) {
            library(app).update("insert into watched_folder (path) values ('C:/not-there')");
        }
        assertThrows(Exception.class, () -> start(personal, "accounts").close());
    }

    private static JdbcTemplate library(ConfigurableApplicationContext app) {
        return new JdbcTemplate(app.getBean("libraryDataSource", DataSource.class));
    }

    private static Path folder() {
        return Path.of("target", "test-data", "old-" + System.nanoTime()).toAbsolutePath();
    }

    private static ConfigurableApplicationContext start(Path dir, String mode) {
        var args = new ArrayList<>(List.of("--snapfind.data-dir=" + dir.toString().replace('\\', '/'), "--server.port=0", "--spring.profiles.active=" + mode));
        return SpringApplication.run(SnapFindApplication.class, args.toArray(String[]::new));
    }
}
