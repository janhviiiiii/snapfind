package com.snapfind.account;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.ColumnDefault;

/** Someone with their own library. Never sent to the app as it is, since it holds the hashes. */
@Entity
@Table(indexes = @Index(columnList = "email", unique = true))
class Account {
    /** 32 random hex digits. Snaps point here, so a changed email changes nothing else. */
    @Id @Column(length = 32) String id;
    @Column(nullable = false, length = 254) String email;
    @Column(nullable = false, length = 60) String name;
    @Column(nullable = false, length = 100) String passwordHash;
    @Column(nullable = false, length = 64) String recoveryHash;
    /** Goes up to log every device out. A session made under an older number stops working. */
    @Column(nullable = false) @ColumnDefault("1") int sessionVersion = 1;
    @Column(nullable = false) Instant createdAt;
}
