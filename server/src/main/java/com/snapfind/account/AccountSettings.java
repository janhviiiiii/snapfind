package com.snapfind.account;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param signUp      whether new people can join
 * @param invite      a code new people need, or blank
 * @param quotaMb     how much one person can store
 * @param maxSnaps    how many files one person can store
 * @param maxAccounts how many people can join altogether
 */
@ConfigurationProperties("snapfind.accounts")
record AccountSettings(boolean signUp, String invite, long quotaMb, long maxSnaps, long maxAccounts) {
    boolean needsInvite() {
        return invite != null && !invite.isBlank();
    }

    long quota() {
        return quotaMb * 1024 * 1024;
    }
}
