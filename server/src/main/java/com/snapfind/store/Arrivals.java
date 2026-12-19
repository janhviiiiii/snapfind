package com.snapfind.store;

import java.io.IOException;

/** Gets someone's library ready before their request is answered. With everything on this computer, it always is. */
public interface Arrivals {
    default void bring(String owner) throws IOException {}

    /** A new library was made here, so there is nothing to bring. */
    default void made(String owner) {}
}
