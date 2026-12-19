package com.snapfind.library;

import com.snapfind.store.Keeper;
import com.snapfind.store.Place;
import com.snapfind.store.Who;
import com.snapfind.add.Importer;
import com.snapfind.add.Samples;
import com.snapfind.search.SnapIndex;
import com.snapfind.snap.*;
import com.snapfind.understand.Question;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * The current person's snaps, and nobody else's. They're in a database of their own, and the owner is still checked here as well.
 * Everything that answers a request goes through here, so no page can forget to check who is asking.
 * Someone else's snap looks exactly like one that doesn't exist.
 */
@Component
public class Library {
    private static final int MAX_AT_ONCE = 5000;
    private final Who who;
    private final SnapRepository snaps;
    private final PreferenceRepository preferences;
    private final SnapIndex index;
    private final Importer importer;
    private final Samples samples;
    private final Place place;
    private final Keeper keeper;

    Library(Who who, SnapRepository snaps, PreferenceRepository preferences, SnapIndex index, Importer importer, Samples samples, Place place, Keeper keeper) {
        this.who = who;
        this.snaps = snaps;
        this.preferences = preferences;
        this.index = index;
        this.importer = importer;
        this.samples = samples;
        this.place = place;
        this.keeper = keeper;
    }

    // ---- Looking

    public Snap one(String id) {
        return snaps.findByIdAndOwner(id, who.owner()).orElseThrow();
    }

    /** In the order asked for. Leaves out any that aren't here. */
    public List<Snap> some(List<String> ids) {
        if (ids == null || ids.size() > MAX_AT_ONCE) throw new IllegalArgumentException("Pick fewer at a time");
        Map<String, Snap> byId = snaps.findByOwnerAndIdIn(who.owner(), ids).stream().collect(Collectors.toMap(s -> s.id, Function.identity()));
        return ids.stream().distinct().map(byId::get).filter(Objects::nonNull).toList();
    }

    public List<Snap> all() {
        return snaps.findByOwner(who.owner());
    }

    /** Everything that isn't in the trash. */
    public List<Snap> kept() {
        return snaps.findByOwnerAndTrashed(who.owner(), false);
    }

    /** Still being read, or couldn't be. */
    public List<Snap> unfinished() {
        return snaps.findByOwnerAndStatusInAndTrashed(who.owner(), List.of(Snap.Status.WAITING, Snap.Status.FAILED), false);
    }

    public long count() {
        return snaps.countByOwner(who.owner());
    }

    public long waiting() {
        return snaps.countByOwnerAndStatus(who.owner(), Snap.Status.WAITING);
    }

    public SnapIndex.Hits search(Question q, Kind kind, String tag, boolean starred, boolean trashed, int limit) throws IOException {
        return index.search(who.owner(), q, kind, tag, starred, trashed, limit);
    }

    public List<Snap> similar(Snap s, int limit) throws IOException {
        return s.text.isBlank() ? List.of() : some(index.similar(who.owner(), s, limit));
    }

    public Path file(Snap s) {
        return keeper.need(s.owner, place.file(who.owner(), mine(s).id));
    }

    public Path thumb(Snap s) {
        return keeper.need(s.owner, place.thumb(who.owner(), mine(s).id));
    }

    // ---- Changing

    public Importer.Added add(String name, byte[] bytes, Instant takenAt) throws IOException {
        return importer.add(who.owner(), name, bytes, takenAt, Set.of());
    }

    public void addSamples() throws IOException {
        samples.add(who.owner());
    }

    /** Returns null if the same file is already here. */
    public Snap restore(Snap s, byte[] bytes) throws IOException {
        return importer.restore(who.owner(), s, bytes);
    }

    /** For one from a backup. Others get theirs when they're read. */
    public void setThumb(Snap s, byte[] jpeg) throws IOException {
        Path thumb = place.thumb(who.owner(), mine(s).id);
        Files.write(thumb, jpeg);
        keeper.added(s.owner, thumb);
    }

    public Snap save(Snap s) throws IOException {
        return saveAll(List.of(s)).getFirst();
    }

    public List<Snap> saveAll(List<Snap> changed) throws IOException {
        changed.forEach(this::mine);
        List<Snap> saved = snaps.saveAll(changed);
        findable(saved);
        return saved;
    }

    public void findable(Collection<Snap> changed) throws IOException {
        index.putAll(who.owner(), changed.stream().map(this::mine).filter(s -> s.status != Snap.Status.WAITING).toList());
    }

    public void retry(Snap s) {
        importer.retry(mine(s));
    }

    public void deleteForever(Snap s) throws IOException {
        importer.deleteForever(mine(s));
    }

    // ---- The monthly budget

    public Optional<BigDecimal> budget() {
        return preferences.findById(Preference.BUDGET).map(p -> new BigDecimal(p.content));
    }

    /** Null clears it. */
    public void setBudget(BigDecimal amount) {
        if (amount == null) preferences.deleteById(Preference.BUDGET);
        else preferences.save(new Preference(Preference.BUDGET, amount.toPlainString()));
    }

    /** A second look, so a mistake elsewhere stops here instead of showing or changing someone else's snap. */
    private Snap mine(Snap s) {
        if (!who.owner().equals(s.owner)) throw new NoSuchElementException();
        return s;
    }
}
