package com.snapfind.export;

import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Opens a zip without trusting it. A tiny file can unpack into something huge, so this stops at a limit. */
class Unpacker {
    private final ZipInputStream zip;
    private final boolean limited;
    private long left;

    /** @param most how many bytes may come out altogether, or 0 for no limit */
    Unpacker(InputStream in, long most) {
        zip = new ZipInputStream(in);
        limited = most > 0;
        left = most;
    }

    /** The name of the next file inside, or null at the end. */
    String next() throws IOException {
        ZipEntry entry = zip.getNextEntry();
        return entry == null ? null : entry.getName();
    }

    /** Reads the whole current file. Skipping one unread would still unpack it, so read every file through here. */
    byte[] read(long most) throws IOException {
        byte[] bytes = zip.readNBytes((int) Math.min(most + 1, Integer.MAX_VALUE - 16));
        left -= bytes.length + 100; // even an empty file costs a little
        if (bytes.length > most || limited && left < 0) throw new IllegalArgumentException("That backup is too big to bring back here");
        return bytes;
    }
}
