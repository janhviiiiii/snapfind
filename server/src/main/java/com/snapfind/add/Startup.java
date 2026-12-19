package com.snapfind.add;

import com.snapfind.search.SnapIndex;
import com.snapfind.snap.Snap;
import com.snapfind.snap.SnapRepository;
import com.snapfind.store.Current;
import com.snapfind.store.Place;
import java.io.IOException;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

/** Gets the search index and any unfinished reading back in order. */
@Component
@Order(2)
public class Startup implements ApplicationRunner {
    private static final int BATCH = 200;
    private final SnapRepository snaps;
    private final SnapIndex index;
    private final Importer importer;
    private final Place place;

    Startup(SnapRepository snaps, SnapIndex index, Importer importer, Place place) {
        this.snaps = snaps;
        this.index = index;
        this.importer = importer;
        this.place = place;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (String owner : place.owners()) {
            try {
                open(owner);
            } catch (Exception e) { // one damaged library shouldn't keep everyone else out
                LoggerFactory.getLogger(Startup.class).error("Library {} couldn't be opened", owner, e);
            }
        }
    }

    /** Rebuilds the search index if it needs it, and carries on reading whatever was left. */
    public void open(String owner) throws IOException {
        Current.in(owner, () -> tidy(owner));
    }

    private void tidy(String owner) throws IOException {
        // The index is only a copy of the database, so if they disagree, rebuild it
        if (index.outdated(owner) || index.size(owner) != snaps.count() - snaps.countByStatus(Snap.Status.WAITING)) rebuild(owner);
        importer.resume(owner);
    }

    private void rebuild(String owner) throws IOException {
        index.clear(owner);
        for (int i = 0; ; i++) {
            var page = snaps.findAll(PageRequest.of(i, BATCH, Sort.by("id")));
            index.putAll(owner, page.stream().filter(s -> s.status != Snap.Status.WAITING).toList());
            if (!page.hasNext()) break;
        }
        index.markCurrent(owner);
    }
}
