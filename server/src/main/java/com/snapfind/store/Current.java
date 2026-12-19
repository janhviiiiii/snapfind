package com.snapfind.store;

/** Says whose library a piece of background work is about. Answering a request doesn't need this, since the login says it. */
public final class Current {
    public interface Work<T, E extends Exception> {
        T run() throws E;
    }

    public interface Job<E extends Exception> {
        void run() throws E;
    }

    private static final ThreadLocal<String> OWNER = new ThreadLocal<>();

    private Current() {}

    public static <T, E extends Exception> T get(String owner, Work<T, E> work) throws E {
        String before = OWNER.get();
        OWNER.set(owner);
        try {
            return work.run();
        } finally {
            if (before == null) OWNER.remove();
            else OWNER.set(before);
        }
    }

    public static <E extends Exception> void in(String owner, Job<E> job) throws E {
        get(owner, () -> {
            job.run();
            return null;
        });
    }

    static String owner() {
        return OWNER.get();
    }
}
