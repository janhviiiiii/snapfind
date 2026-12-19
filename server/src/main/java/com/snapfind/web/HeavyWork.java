package com.snapfind.web;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import org.springframework.stereotype.Component;

/** Keeps big jobs from piling up: one at a time per person, and a few at a time for everyone together. */
@Component
class HeavyWork {
    interface Job<T> {
        T run() throws IOException;
    }

    private final Semaphore places = new Semaphore(3);
    private final Set<String> busy = ConcurrentHashMap.newKeySet();

    <T> T run(String owner, Job<T> job) throws IOException {
        if (!busy.add(owner)) throw new IllegalStateException("Still working on your last one. Try again when it's done.");
        try {
            if (!places.tryAcquire()) throw new IllegalStateException("SnapFind is busy. Try again in a minute.");
            try {
                return job.run();
            } finally {
                places.release();
            }
        } finally {
            busy.remove(owner);
        }
    }
}
