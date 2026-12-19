package com.snapfind.cloud;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.ZipInputStream;

/** H2 copies a database into a zip. This names those copies and unpacks them again. */
final class Copies {
    static final String LOGINS = "logins.zip";
    private static final String DATABASE = "snapfind.mv.db";

    private Copies() {}

    static String library(String owner) {
        return "people/" + owner + "/library.zip";
    }

    /** @return false if no copy was ever made */
    static boolean bring(CloudStore store, String name, Path folder) throws IOException {
        Files.createDirectories(folder);
        Path zip = folder.resolve("copy.zip"), part = folder.resolve("copy.part");
        if (!store.get(name, zip)) return false;
        try (var in = new ZipInputStream(Files.newInputStream(zip))) {
            for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                if (!e.getName().equals(DATABASE)) continue;
                Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
                Files.move(part, folder.resolve(DATABASE), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                return true;
            }
            throw new IOException("A stored copy has no database in it");
        } finally {
            Files.deleteIfExists(part);
            Files.deleteIfExists(zip);
        }
    }
}
