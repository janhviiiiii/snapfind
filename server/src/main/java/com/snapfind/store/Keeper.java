package com.snapfind.store;

import java.nio.file.Path;

/** Told about every change to a library, so it can be kept somewhere that outlives this computer. Does nothing unless cloud storage is on. */
public interface Keeper {
    /** A file was written. Call before {@link #changed}. */
    default void added(String owner, Path file) {}

    default void removed(String owner, Path file) {}

    /** Something in the library's database changed. */
    default void changed(String owner) {}

    default void loginsChanged() {}

    /** The whole library was deleted. */
    default void gone(String owner) {}

    /** Makes sure a file is on this computer before it's opened. Returns the same path, even if there is no such file. */
    default Path need(String owner, Path file) {
        return file;
    }
}
