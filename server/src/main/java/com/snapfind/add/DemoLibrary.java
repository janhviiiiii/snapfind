package com.snapfind.add;

import com.snapfind.config.AppSettings;
import com.snapfind.snap.Snap;
import com.snapfind.snap.SnapRepository;
import com.snapfind.store.Current;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Keeps a library of made-up samples for visitors to look at. */
@Component
public class DemoLibrary {
    private static final Duration WEEK = Duration.ofDays(7);
    private final SnapRepository snaps;
    private final Samples samples;
    private final Importer importer;
    private final AppSettings settings;
    private final AtomicBoolean redrawing = new AtomicBoolean();

    DemoLibrary(SnapRepository snaps, Samples samples, Importer importer, AppSettings settings) {
        this.snaps = snaps;
        this.samples = samples;
        this.importer = importer;
        this.settings = settings;
    }

    /** Adds the samples if there are none. They mention dates like "next week", so old ones get swapped for fresh ones. */
    public void freshen(String owner) throws Exception {
        if (!redrawing.compareAndSet(false, true)) return;
        boolean old = false;
        try {
            old = Current.get(owner, () -> {
                if (snaps.count() > 0) return settings.redrawDemo() && snaps.findAll().stream().noneMatch(s -> s.addedAt.isAfter(Instant.now().minus(WEEK)));
                samples.add(owner);
                return false;
            });
        } finally {
            if (!old) redrawing.set(false);
        }
        if (old) Thread.ofVirtual().start(() -> redraw(owner));
    }

    /** Visitors see the old ones meanwhile. */
    private void redraw(String owner) {
        try {
            Current.in(owner, () -> {
                var old = snaps.findAll();
                samples.add(owner);
                waitUntilRead(owner);
                var now = snaps.findAll();
                for (Snap s : old)
                    if (now.stream().anyMatch(n -> n.name.equals(s.name) && !n.id.equals(s.id) && n.status == Snap.Status.READY)) importer.deleteForever(s);
            });
        } catch (Exception e) {
            LoggerFactory.getLogger(DemoLibrary.class).warn("Could not redraw the samples", e);
        } finally {
            redrawing.set(false);
        }
    }

    /** Waits for the full reads too. Returns how many couldn't be read. */
    public long waitUntilRead(String owner) throws InterruptedException {
        return Current.get(owner, () -> {
            while (snaps.countByStatus(Snap.Status.WAITING) + snaps.countByQuickTrue() > 0) Thread.sleep(250);
            return snaps.countByStatus(Snap.Status.FAILED);
        });
    }
}
