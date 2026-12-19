package com.snapfind.snap;

import jakarta.persistence.*;

/** Fingerprint of a file the user deleted for good, so a watched folder doesn't bring it back. */
@Entity
public class ForgottenFile {
    @Id @Column(length = 64) public String sha256;

    protected ForgottenFile() {}

    public ForgottenFile(String sha256) {
        this.sha256 = sha256;
    }
}
