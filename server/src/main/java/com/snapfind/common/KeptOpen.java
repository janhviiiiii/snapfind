package com.snapfind.common;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Keeps things that are slow to open, such as a database, open while they're being used.
 * Ones nobody has used for a while get closed. One that's in use never is.
 */
public final class KeptOpen<T extends AutoCloseable> implements AutoCloseable {
    public interface Opener<T> {
        T open(String key) throws Exception;
    }

    public interface Use<T, R, E extends Exception> {
        R with(T thing) throws E;
    }

    private static final class Entry<T extends AutoCloseable> {
        T thing;
        int users;
        long lastUsed;
    }

    private final Opener<T> opener;
    private final int most;
    private final long idleMillis;
    private final Map<String, Entry<T>> open = new HashMap<>();

    public KeptOpen(int most, long idleMillis, Opener<T> opener) {
        this.most = most;
        this.idleMillis = idleMillis;
        this.opener = opener;
    }

    public <R, E extends Exception> R use(String key, Use<T, R, E> use) throws E {
        Entry<T> e = take(key);
        try {
            return use.with(e.thing);
        } finally {
            synchronized (this) {
                e.users--;
                e.lastUsed = System.currentTimeMillis();
            }
        }
    }

    private synchronized Entry<T> take(String key) {
        Entry<T> e = open.get(key);
        if (e == null) {
            tidy();
            e = new Entry<>();
            try {
                e.thing = opener.open(key);
            } catch (Exception problem) {
                throw new IllegalArgumentException("That library couldn't be opened", problem);
            }
            open.put(key, e);
        }
        e.users++;
        return e;
    }

    /** Closes whatever has sat unused too long, and the longest unused if there are still too many. */
    private void tidy() {
        long now = System.currentTimeMillis();
        for (Iterator<Entry<T>> i = open.values().iterator(); i.hasNext(); ) {
            Entry<T> e = i.next();
            if (e.users == 0 && now - e.lastUsed > idleMillis) {
                i.remove();
                shut(e);
            }
        }
        while (open.size() >= most) {
            var oldest = open.entrySet().stream().filter(x -> x.getValue().users == 0).min((a, b) -> Long.compare(a.getValue().lastUsed, b.getValue().lastUsed));
            if (oldest.isEmpty()) return; // all busy, so go over for now
            open.remove(oldest.get().getKey());
            shut(oldest.get().getValue());
        }
    }

    /** Closes one now, used or not. Only for something about to be deleted. */
    public synchronized void drop(String key) {
        Entry<T> e = open.remove(key);
        if (e != null) shut(e);
    }

    public synchronized int count() {
        return open.size();
    }

    private static void shut(Entry<?> e) {
        try {
            e.thing.close();
        } catch (Exception ignored) {
            // nothing more can be done with it
        }
    }

    @Override
    public synchronized void close() {
        open.values().forEach(KeptOpen::shut);
        open.clear();
    }
}
