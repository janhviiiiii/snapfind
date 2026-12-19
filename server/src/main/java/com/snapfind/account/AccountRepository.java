package com.snapfind.account;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface AccountRepository extends JpaRepository<Account, String> {
    Optional<Account> findByEmail(String email);
    boolean existsByEmail(String email);

    @Query("select a.sessionVersion from Account a where a.id = :id")
    Optional<Integer> sessionVersion(String id);
}
