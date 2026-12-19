package com.snapfind.cloud;

import com.snapfind.store.Keeper;
import com.snapfind.store.LibraryDatabases;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/**
 * Copies every change to cloud storage a moment after it happens, so nobody waits for it.
 * One thing at a time, in order: files go before the database that mentions them. What fails is tried again until it works.
 */
@Component
@ConditionalOnBooleanProperty("snapfind.cloud.on")
class CloudKeeper implements Keeper {
    private interface Task {
        void run() throws Exception;
    }

    private static final Logger log = LoggerFactory.getLogger(CloudKeeper.class);
    private static final Pattern PERSON = Pattern.compile("[0-9a-f]{32}");
    private static final long GATHER = 700, LAST_CHANCE = 22_000; // web hosts give about 30 seconds to finish up
    private final CloudStore store;
    private final LibraryDatabases libraries;
    private final DataSource logins;
    private final LinkedHashMap<String, Task> waiting = new LinkedHashMap<>();
    private final Thread worker = Thread.ofPlatform().name("cloud").daemon().unstarted(this::work);
    private boolean busy, closing;

    CloudKeeper(CloudStore store, LibraryDatabases libraries, @Qualifier("accountDataSource") DataSource logins) {
        this.store = store;
        this.libraries = libraries;
        this.logins = logins;
        worker.start();
    }

    /** The demo isn't, since it can be drawn again. */
    private static boolean kept(String owner) {
        return owner != null && PERSON.matcher(owner).matches();
    }

    private static String name(String owner, Path file) {
        return "people/" + owner + "/" + file.getParent().getFileName() + "/" + file.getFileName();
    }

    /** Asking again for the same thing moves it to the back, so a database goes after everything it mentions. */
    private synchronized void ask(String name, Task task) {
        waiting.remove(name);
        waiting.put(name, task);
        notifyAll();
    }

    @Override
    public void added(String owner, Path file) {
        if (!kept(owner)) return;
        String name = name(owner, file);
        ask(name, () -> {
            if (Files.exists(file)) store.put(name, file);
        });
    }

    @Override
    public void removed(String owner, Path file) {
        if (!kept(owner)) return;
        String name = name(owner, file);
        ask(name, () -> store.delete(name));
    }

    @Override
    public void changed(String owner) {
        if (!kept(owner)) return;
        String name = Copies.library(owner);
        ask(name, () -> copy(name, to -> {
            if (libraries.exists(owner)) libraries.copy(owner, to);
        }));
    }

    @Override
    public void loginsChanged() {
        ask(Copies.LOGINS, () -> copy(Copies.LOGINS, to -> {
            try (var c = logins.getConnection()) {
                LibraryDatabases.copy(c, to);
            }
        }));
    }

    @Override
    public synchronized void gone(String owner) {
        if (!kept(owner)) return;
        String folder = "people/" + owner + "/";
        waiting.keySet().removeIf(k -> k.startsWith(folder));
        ask(folder, () -> store.deleteAll(folder));
    }

    @Override
    public Path need(String owner, Path file) {
        if (!kept(owner) || Files.exists(file)) return file;
        try {
            store.get(name(owner, file), file);
            return file;
        } catch (IOException e) {
            log.warn("A file couldn't be fetched", e);
            throw new IllegalStateException("That file couldn't be fetched. Try again in a minute.");
        }
    }

    private interface Copying {
        void to(Path file) throws Exception;
    }

    private void copy(String name, Copying how) throws Exception {
        Path folder = Files.createTempDirectory("snapfind"), zip = folder.resolve("copy.zip");
        try {
            how.to(zip);
            if (Files.exists(zip)) store.put(name, zip);
        } finally {
            Files.deleteIfExists(zip);
            Files.deleteIfExists(folder);
        }
    }

    private void work() {
        int failed = 0;
        try {
            while (true) {
                Map.Entry<String, Task> next = next();
                if (next == null) return;
                try {
                    next.getValue().run();
                    failed = 0;
                } catch (Exception | OutOfMemoryError e) {
                    log.warn("Couldn't save {} to the cloud. Trying again soon.", next.getKey().replaceAll("[0-9a-f]{32}", "..."), e);
                    again(next.getKey(), next.getValue(), Math.min(6, failed++));
                }
            }
        } catch (InterruptedException e) {
            // told to stop
        }
    }

    /** Null once there's nothing left and SnapFind is stopping. */
    private synchronized Map.Entry<String, Task> next() throws InterruptedException {
        busy = false;
        if (waiting.isEmpty()) {
            while (waiting.isEmpty() && !closing) wait();
            if (!closing) wait(GATHER); // changes often come several at a time
        }
        if (waiting.isEmpty()) return closing ? null : next();
        busy = true;
        return waiting.pollFirstEntry();
    }

    private synchronized void again(String name, Task task, int failed) throws InterruptedException {
        // If its whole library is about to go, saving part of it would bring it back
        boolean deleted = waiting.keySet().stream().anyMatch(k -> k.endsWith("/") && name.startsWith(k));
        if (!deleted) waiting.putIfAbsent(name, task);
        long until = System.currentTimeMillis() + (1000L << failed);
        while (!closing && System.currentTimeMillis() < until) wait(Math.max(1, until - System.currentTimeMillis()));
        if (closing) wait(500);
    }

    synchronized boolean done() {
        return waiting.isEmpty() && !busy;
    }

    /** Finishes what's waiting before SnapFind stops. */
    @PreDestroy
    void close() throws InterruptedException {
        synchronized (this) {
            closing = true;
            notifyAll();
        }
        worker.join(LAST_CHANCE);
        synchronized (this) {
            if (!done()) log.error("{} changes didn't reach the cloud in time", waiting.size() + 1);
        }
        worker.interrupt();
    }
}
