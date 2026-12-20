package com.snapfind.snap;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import java.util.TreeSet;
import org.hibernate.annotations.ColumnDefault;

/** One screenshot, photo, PDF or text file, plus everything SnapFind worked out about it. */
@Entity
@Table(indexes = @Index(columnList = "owner, sha256", unique = true))
public class Snap {
    public enum Status { WAITING, READY, FAILED }

    /** The owner in personal mode, where there's only one library. */
    public static final String LOCAL = "local";

    /** The owner of the made-up samples anyone can look at, in accounts mode. */
    public static final String DEMO = "demo";

    @Id public String id;
    /** The account this belongs to. Left out of backups, so a backup can't claim to be someone else's. */
    @JsonIgnore @Column(nullable = false, length = 32) @ColumnDefault("'local'") public String owner = LOCAL;
    @Column(nullable = false) public String name;
    @Column(nullable = false) public String contentType;
    @Column(nullable = false, length = 64) public String sha256;
    /** Picture fingerprint, for spotting near-identical images. */
    public Long fingerprint;
    public long size;
    public int width;
    public int height;

    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) public Status status = Status.WAITING;
    public String problem;
    /** Only read quickly so far. A full read is still to come. Null in libraries from before there were two. */
    public Boolean quick;

    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) public Kind kind = Kind.OTHER;
    /** Why this kind was picked, in plain words. */
    @Column(length = 500) public String kindReason;

    @Lob @Column(columnDefinition = "CLOB") public String text = "";
    /** Position of every word in the picture, as JSON, so matches can be highlighted. */
    @Lob @Column(columnDefinition = "CLOB") public String words = "[]";
    /** Links, phone numbers, emails and so on, as JSON. */
    @Lob @Column(columnDefinition = "CLOB") public String details = "{}";

    public BigDecimal amount;
    /** A date found inside the snap, such as a travel date. */
    public LocalDate mentionedDate;
    /** When the file was made. */
    @Column(nullable = false) public Instant takenAt;
    @Column(nullable = false) public Instant addedAt;

    public boolean starred;
    public boolean trashed;
    /** Looks like it holds a card, Aadhaar or PAN number, or a password. */
    public boolean sensitive;
    @Column(length = 2000) public String note = "";

    @ElementCollection(fetch = FetchType.EAGER)
    public Set<String> tags = new TreeSet<>();

    /** The date that matters for searching: the one written in the snap, or else when it was taken. */
    public LocalDate day() {
        return mentionedDate != null ? mentionedDate : takenAt.atZone(ZoneId.systemDefault()).toLocalDate();
    }
}
