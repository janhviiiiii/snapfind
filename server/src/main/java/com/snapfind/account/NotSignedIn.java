package com.snapfind.account;

/** The email, password or recovery code was wrong. The message never says which. */
class NotSignedIn extends RuntimeException {
    NotSignedIn(String message) {
        super(message);
    }
}
