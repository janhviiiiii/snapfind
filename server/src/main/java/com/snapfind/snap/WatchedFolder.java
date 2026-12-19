package com.snapfind.snap;

import jakarta.persistence.*;

@Entity
public class WatchedFolder {
    @Id @Column(length = 1000) public String path;

    protected WatchedFolder() {}

    public WatchedFolder(String path) {
        this.path = path;
    }
}
