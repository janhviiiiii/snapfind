package com.snapfind.account;

import com.snapfind.snap.Snap;
import com.snapfind.store.Current;
import com.snapfind.store.LibraryDatabases;
import com.snapfind.store.Place;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Earlier versions kept everyone's snaps in one database. This moves them into one database each.
 * The old copy is only removed once everything has arrived, so being cut short loses nothing: it starts again next time.
 */
final class OldLayout {
    private static final Logger log = LoggerFactory.getLogger(OldLayout.class);

    private OldLayout() {}

    static void refusePersonal(DataSource accounts) {
        var db = new JdbcTemplate(accounts);
        boolean personal = has(db, "SNAP") && db.queryForObject("select count(*) from snap where owner = ?", Integer.class, Snap.LOCAL) > 0
                || has(db, "WATCHED_FOLDER") && db.queryForObject("select count(*) from watched_folder", Integer.class) > 0;
        if (personal) throw new IllegalStateException("This data folder holds a personal library. Accounts need a data folder of their own.");
    }

    static void split(DataSource accounts, AccountRepository people, LibraryDatabases libraries, Place place, Path root) throws IOException {
        var from = new JdbcTemplate(accounts);
        if (!has(from, "SNAP")) return;
        for (Account a : people.findAll()) {
            libraries.create(a.id);
            var to = new JdbcTemplate(libraries);
            List<Map<String, Object>> snaps = from.queryForList("select * from snap where owner = ?", a.id);
            for (var snap : snaps) {
                String id = (String) snap.get("ID");
                copy(root.resolve("files").resolve(id), place.file(a.id, id));
                copy(root.resolve("thumbs").resolve(id + ".jpg"), place.thumb(a.id, id));
            }
            Current.in(a.id, () -> {
                for (var snap : snaps) { // some may have arrived before an interruption
                    to.update("delete from snap_tags where snap_id = ?", snap.get("ID"));
                    to.update("delete from snap where id = ?", snap.get("ID"));
                    insert(to, "snap", snap);
                }
                for (var tag : from.queryForList("select t.* from snap_tags t join snap s on s.id = t.snap_id where s.owner = ?", a.id)) insert(to, "snap_tags", tag);
                for (var p : from.queryForList("select content from preference where name = ?", "budget:" + a.id))
                    to.update("merge into preference (name, content) key (name) values ('budget', ?)", p.get("CONTENT"));
                if (to.queryForObject("select count(*) from snap", Integer.class) < snaps.size()) throw new IllegalStateException("Not every snap arrived");
            });
            log.info("Moved {} snaps into a database of their own", snaps.size());
        }
        for (String table : List.of("snap_tags", "snap", "preference", "forgotten_file", "watched_folder")) from.execute("drop table if exists " + table);
        for (String folder : List.of("files", "thumbs", "index")) clear(root.resolve(folder));
    }

    private static boolean has(JdbcTemplate db, String table) {
        return db.queryForObject("select count(*) from information_schema.tables where table_schema = 'PUBLIC' and table_name = ?", Integer.class, table) > 0;
    }

    private static void copy(Path from, Path to) throws IOException {
        if (Files.exists(from)) Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
    }

    /** The column names come from the old database itself, never from a person. */
    private static void insert(JdbcTemplate to, String table, Map<String, Object> row) {
        var columns = new TreeSet<>(row.keySet());
        String marks = String.join(", ", columns.stream().map(c -> "?").toList());
        to.update("insert into " + table + " (" + String.join(", ", columns) + ") values (" + marks + ")", columns.stream().map(row::get).toArray());
    }

    /** These folders only ever hold files SnapFind made, side by side. */
    private static void clear(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) return;
        try (var files = Files.list(folder)) {
            for (Path f : files.toList()) Files.delete(f);
        }
        Files.delete(folder);
    }
}
