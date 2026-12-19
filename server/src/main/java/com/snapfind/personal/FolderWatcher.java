package com.snapfind.personal;

import com.snapfind.add.Importer;
import com.snapfind.config.AppSettings;
import com.snapfind.snap.WatchedFolder;
import com.snapfind.snap.WatchedFolderRepository;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** Watches folders you choose and adds new files as they appear. Your originals are never changed. */
@Service
@Profile("!accounts")
class FolderWatcher {
    private static final Logger log = LoggerFactory.getLogger(FolderWatcher.class);
    private static final String SUPPORTED = ".*\\.(png|jpe?g|gif|bmp|webp|pdf|txt|md)";
    private static final long MAX_SIZE = 25L * 1024 * 1024;

    private final WatchedFolderRepository folders;
    private final Importer importer;
    private final AppSettings settings;
    private final WatchService watcher = FileSystems.getDefault().newWatchService();
    private final Map<WatchKey, Path> watching = new ConcurrentHashMap<>();

    FolderWatcher(WatchedFolderRepository folders, Importer importer, AppSettings settings) throws IOException {
        this.folders = folders;
        this.importer = importer;
        this.settings = settings;
    }

    public void start() {
        Thread.ofVirtual().name("folder-watcher").start(this::listen);
        for (WatchedFolder f : folders.findAll()) {
            try {
                watch(Path.of(f.path));
            } catch (IOException e) {
                log.warn("Can't watch {} right now", f.path);
            }
        }
    }

    public List<String> list() {
        return folders.findAll().stream().map(f -> f.path).sorted().toList();
    }

    public void add(String text) throws IOException {
        Path folder;
        try {
            folder = Path.of(text.strip().replace("\"", "")).toRealPath();
        } catch (IOException | InvalidPathException e) {
            throw new IllegalArgumentException("That folder doesn't exist. Copy the full path from File Explorer's address bar.");
        }
        if (!Files.isDirectory(folder)) throw new IllegalArgumentException("That's a file, not a folder.");
        if (folder.startsWith(Path.of(settings.dataDir()).toRealPath()))
            throw new IllegalArgumentException("That's SnapFind's own storage folder. Pick a different one.");
        folders.save(new WatchedFolder(folder.toString()));
        if (!watching.containsValue(folder)) watch(folder);
    }

    public void remove(String path) {
        folders.deleteById(path);
        watching.entrySet().removeIf(e -> {
            if (!e.getValue().toString().equals(path)) return false;
            e.getKey().cancel();
            return true;
        });
    }

    private void watch(Path folder) throws IOException {
        watching.put(folder.register(watcher, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_MODIFY), folder);
        Thread.ofVirtual().start(() -> {
            try (var files = Files.list(folder)) {
                files.forEach(this::take);
            } catch (IOException e) {
                log.warn("Couldn't look through {}", folder, e);
            }
        });
    }

    private void listen() {
        try {
            while (true) {
                WatchKey key = watcher.take();
                Path folder = watching.get(key);
                for (WatchEvent<?> event : key.pollEvents()) {
                    if (folder == null || !(event.context() instanceof Path name)) continue;
                    Path file = folder.resolve(name);
                    Thread.ofVirtual().start(() -> {
                        if (finishedWriting(file)) take(file);
                    });
                }
                key.reset();
            }
        } catch (InterruptedException | ClosedWatchServiceException stopping) {
            // the app is closing
        }
    }

    /** A new file may still be copying, so wait until its size stops changing. */
    private static boolean finishedWriting(Path file) {
        try {
            long last = -1;
            for (int i = 0; i < 60; i++) {
                long size = Files.size(file);
                if (size > 0 && size == last) return true;
                last = size;
                Thread.sleep(500);
            }
        } catch (IOException gone) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return false;
    }

    private void take(Path file) {
        try {
            if (Files.isRegularFile(file) && file.getFileName().toString().toLowerCase().matches(SUPPORTED) && Files.size(file) <= MAX_SIZE)
                importer.addFromFolder(file);
        } catch (Exception e) {
            log.warn("Couldn't add {}", file, e);
        }
    }

    @PreDestroy
    void stop() throws IOException {
        watcher.close();
    }
}
