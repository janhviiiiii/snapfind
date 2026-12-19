package com.snapfind.snap;

import jakarta.persistence.*;

/** One setting that all of a person's devices share, such as the monthly budget. */
@Entity
public class Preference {
    @Id @Column(length = 40) public String name;
    @Column(length = 400) public String content;

    public static final String BUDGET = "budget";

    protected Preference() {}

    public Preference(String name, String content) {
        this.name = name;
        this.content = content;
    }
}
