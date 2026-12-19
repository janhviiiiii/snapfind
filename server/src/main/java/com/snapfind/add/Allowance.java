package com.snapfind.add;

/** Decides whether someone may store one more file. */
public interface Allowance {
    /** Why this file can't be stored, or null if it can. */
    String problem(String owner, long bytes);
}
