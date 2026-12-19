package com.snapfind.store;

import com.snapfind.common.KeptOpen;
import com.snapfind.snap.Snap;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.datasource.AbstractDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Component;

/**
 * One database file per library. Asking for a connection gets the one belonging to whoever this request or job is about,
 * so a query that forgets to say whose snaps it wants still can't reach anyone else's.
 * With nobody to ask for, it fails.
 */
@Component("libraryDataSource")
public class LibraryDatabases extends AbstractDataSource {
    private static final Logger log = LoggerFactory.getLogger(LibraryDatabases.class);
    private final Place place;
    private final ObjectProvider<Who> who;
    /** H2 closes a database when its last connection goes. Holding one open keeps it quick, and letting go is always safe. */
    private final KeptOpen<Connection> open = new KeptOpen<>(40, 10 * 60_000, this::connect);

    LibraryDatabases(Place place, ObjectProvider<Who> who) {
        this.place = place;
        this.who = who;
        place.owners().forEach(this::create); // brings each one up to date before anyone can connect
    }

    @Override
    public Connection getConnection() throws SQLException {
        String background = Current.owner();
        String owner = background != null ? background : who.getObject().owner();
        return open.use(owner, kept -> connect(owner));
    }

    @Override
    public Connection getConnection(String user, String password) throws SQLException {
        return getConnection();
    }

    /** Never makes a database, so work left over from a deleted account can't bring it back. */
    private Connection connect(String owner) throws SQLException {
        return connect(owner, ";IFEXISTS=TRUE");
    }

    private Connection connect(String owner, String how) throws SQLException {
        return DriverManager.getConnection("jdbc:h2:file:" + place.database(owner).toAbsolutePath() + ";CACHE_SIZE=8192" + how, "sa", "");
    }

    /** Makes someone's library, or adds whatever a newer SnapFind needs to it. */
    public void create(String owner) {
        try {
            Path home = place.of(owner);
            for (String part : new String[]{"db", "files", "thumbs", "index"}) Files.createDirectories(home.resolve(part));
            try (Connection c = connect(owner, "")) {
                Entities.build(new SingleConnectionDataSource(c, true), Snap.class.getPackageName(), "update").destroy();
            }
        } catch (IOException | SQLException e) {
            throw new IllegalStateException("Couldn't make a library", e);
        }
    }

    public boolean exists(String owner) {
        return Files.exists(place.of(owner).resolve("db").resolve("snapfind.mv.db"));
    }

    /** Puts a copy in a zip. Safe while the library is being used. */
    public void copy(String owner, Path zip) throws SQLException {
        open.<Void, SQLException>use(owner, kept -> {
            copy(kept, zip);
            return null;
        });
    }

    public static void copy(Connection database, Path zip) throws SQLException {
        try (var s = database.createStatement()) {
            s.execute("BACKUP TO '" + zip.toAbsolutePath().toString().replace("'", "''") + "'");
        }
    }

    /** Deletes the whole library: database, files and search index. The search index has to be closed first. */
    public void delete(String owner) throws IOException {
        if (Snap.LOCAL.equals(owner)) throw new IllegalArgumentException("The personal library is never deleted");
        Path home = place.of(owner);
        if (!Files.exists(home)) return;
        try (Connection c = connect(owner); var s = c.createStatement()) {
            s.execute("SHUTDOWN"); // also ends anything still using it
        } catch (SQLException e) {
            log.info("A library was already closed or missing its database");
        }
        open.drop(owner);
        Files.walkFileTree(home, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes a) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException e) throws IOException {
                if (e != null) throw e;
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    @PreDestroy
    void close() {
        open.close();
    }
}
