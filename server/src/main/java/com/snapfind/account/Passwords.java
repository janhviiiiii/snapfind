package com.snapfind.account;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/** Hashes passwords with bcrypt, and turns away ones that are easy to guess. */
@Component
@Profile("accounts")
class Passwords {
    static final int MIN = 10, MAX_BYTES = 72; // bcrypt ignores anything past 72 bytes
    private static final int STRENGTH = 12;

    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(STRENGTH);
    private final Set<String> common;
    private final String nobody = bcrypt.encode(UUID.randomUUID().toString());
    /** Hashing is slow on purpose, so a flood of logins mustn't take every processor core. */
    private final Semaphore places = new Semaphore(Math.max(1, Runtime.getRuntime().availableProcessors() / 2));

    Passwords() throws IOException {
        common = new ClassPathResource("common-passwords.txt").getContentAsString(StandardCharsets.UTF_8).lines()
                .filter(l -> !l.isBlank() && !l.startsWith("#")).collect(Collectors.toUnmodifiableSet());
    }

    /** Throws if the password is too weak for this person. */
    void check(String password, String email, String name) {
        if (password == null || password.length() < MIN) throw new IllegalArgumentException("Use at least " + MIN + " characters for your password");
        if (bytes(password) > MAX_BYTES) throw new IllegalArgumentException("That password is too long. Use up to 72 characters.");
        String plain = password.toLowerCase();
        String core = plain.replaceAll("[^\\p{L}]", "");
        if (plain.chars().distinct().count() < 5 || isRun(plain) || common.contains(plain) || common.contains(core))
            throw new IllegalArgumentException("That password is easy to guess. Try a few unrelated words.");
        for (String own : new String[]{email.substring(0, email.indexOf('@')), name})
            if (own.length() >= 4 && plain.contains(own.toLowerCase().strip()))
                throw new IllegalArgumentException("Leave your name and email out of your password");
    }

    /** Like 1234567890 or abcdefghij. */
    private static boolean isRun(String s) {
        int steps = 0;
        for (int i = 1; i < s.length(); i++) if (Math.abs(s.charAt(i) - s.charAt(i - 1)) <= 1) steps++;
        return steps >= s.length() - 2;
    }

    String hash(String password) {
        return whenFree(() -> bcrypt.encode(password));
    }

    /** Takes just as long when there's no such account, so the timing gives nothing away. */
    boolean matches(String password, String hash) {
        boolean usable = password != null && !password.isEmpty() && bytes(password) <= MAX_BYTES;
        boolean same = whenFree(() -> bcrypt.matches(usable ? password : "-", hash == null ? nobody : hash));
        return same && usable && hash != null;
    }

    private <T> T whenFree(java.util.function.Supplier<T> work) {
        try {
            if (!places.tryAcquire(5, TimeUnit.SECONDS)) throw new IllegalStateException("SnapFind is busy. Try again in a minute.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("SnapFind is closing. Try again in a minute.");
        }
        try {
            return work.get();
        } finally {
            places.release();
        }
    }

    private static int bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8).length;
    }
}
