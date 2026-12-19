package com.snapfind.cloud;

import com.snapfind.add.Startup;
import com.snapfind.store.Arrivals;
import com.snapfind.store.Keeper;
import com.snapfind.store.LibraryDatabases;
import com.snapfind.store.Place;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/** Brings someone's library back from cloud storage the first time they're here since SnapFind started. Pictures follow as they're looked at. */
@Component
@ConditionalOnBooleanProperty("snapfind.cloud.on")
class CloudArrivals implements Arrivals {
    private static final Logger log = LoggerFactory.getLogger(CloudArrivals.class);
    private final CloudStore store;
    private final LibraryDatabases libraries;
    private final Place place;
    private final Startup startup;
    private final Keeper keeper;
    private final Set<String> here = ConcurrentHashMap.newKeySet();

    CloudArrivals(CloudStore store, LibraryDatabases libraries, Place place, Startup startup, Keeper keeper) {
        this.store = store;
        this.libraries = libraries;
        this.place = place;
        this.startup = startup;
        this.keeper = keeper;
    }

    /** If it can't be brought, this fails. Starting an empty library instead would replace the real one. */
    @Override
    public void bring(String owner) throws IOException {
        if (here.contains(owner)) return;
        synchronized (this) {
            if (here.contains(owner)) return;
            boolean found = Copies.bring(store, Copies.library(owner), place.of(owner).resolve("db"));
            libraries.create(owner); // adds anything a newer SnapFind needs, or makes an empty one
            if (found) startup.open(owner);
            else {
                log.warn("There was no saved library for {}, so it starts empty", owner);
                keeper.changed(owner);
            }
            here.add(owner);
        }
    }

    @Override
    public void made(String owner) {
        here.add(owner);
        keeper.changed(owner);
    }
}
