package com.snapfind.snap;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Works on whichever library is open. Anything answering a person goes through Library. */
public interface SnapRepository extends JpaRepository<Snap, String> {
    Optional<Snap> findByIdAndOwner(String id, String owner);
    Optional<Snap> findByOwnerAndSha256(String owner, String sha256);
    List<Snap> findByOwner(String owner);
    List<Snap> findByOwnerAndIdIn(String owner, Collection<String> ids);
    List<Snap> findByOwnerAndTrashed(String owner, boolean trashed);
    List<Snap> findByOwnerAndStatusInAndTrashed(String owner, Collection<Snap.Status> statuses, boolean trashed);
    long countByOwner(String owner);
    long countByOwnerAndStatus(String owner, Snap.Status status);
    boolean existsByOwnerNot(String owner);

    @Query("select coalesce(sum(s.size), 0) from Snap s where s.owner = :owner")
    long sizeOf(String owner);

    List<Snap> findByStatus(Snap.Status status);
    List<Snap> findByQuickTrue();
    long countByQuickTrue();
    long countByStatus(Snap.Status status);
}
