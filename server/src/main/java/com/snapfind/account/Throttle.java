package com.snapfind.account;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Counts tries, so nobody can keep guessing passwords or codes. */
@Component
@Profile("accounts")
class Throttle {
    enum Limit {
        SIGN_IN_HERE(5, Duration.ofMinutes(15)), // one email from one address
        SIGN_IN_ADDRESS(30, Duration.ofMinutes(15)),
        SIGN_IN_EMAIL(100, Duration.ofHours(1)), // one email from anywhere. High, so a stranger can't easily lock you out.
        SIGN_UP_ADDRESS(10, Duration.ofHours(1)),
        RECOVER_HERE(5, Duration.ofHours(1)),
        RECOVER_ADDRESS(20, Duration.ofHours(1)),
        CONFIRM(5, Duration.ofMinutes(15)); // typing your password again in Settings

        final int tries;
        final Duration per;

        Limit(int tries, Duration per) {
            this.tries = tries;
            this.per = per;
        }
    }

    private static final int MAX_REMEMBERED = 50_000;

    private static final class Window {
        int used;
        long endsAt;
    }

    private final Map<String, Window> windows = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Window> eldest) {
            return size() > MAX_REMEMBERED;
        }
    };

    /** Counts a try before it happens, so many at once can't slip past. Throws when there have been too many. */
    synchronized void take(Limit limit, String who) {
        long now = System.nanoTime();
        Window w = windows.computeIfAbsent(limit + " " + who, k -> new Window());
        if (w.used == 0 || now - w.endsAt >= 0) {
            w.used = 0;
            w.endsAt = now + limit.per.toNanos();
        }
        if (w.used >= limit.tries) {
            long minutes = Math.max(1, Duration.ofNanos(w.endsAt - now).toMinutes() + 1);
            throw new IllegalStateException("Too many tries. Wait " + minutes + (minutes == 1 ? " minute" : " minutes") + ", then try again.");
        }
        w.used++;
    }

    /** The try was genuine, so it doesn't count. */
    synchronized void giveBack(Limit limit, String who) {
        Window w = windows.get(limit + " " + who);
        if (w != null && w.used > 0) w.used--;
    }

    synchronized void forget(Limit limit, String who) {
        windows.remove(limit + " " + who);
    }

    /** One home gets a whole block of IPv6 addresses, so count the block as one. */
    static String address(String ip) {
        try {
            if (InetAddress.getByName(ip) instanceof Inet6Address six) return HexFormat.of().formatHex(Arrays.copyOf(six.getAddress(), 8));
        } catch (UnknownHostException e) {
            // count it as written
        }
        return ip;
    }
}
