package com.vaultflow.account;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    /** Finds all accounts belonging to a user (paginated). */
    Page<Account> findByUserId(UUID userId, Pageable pageable);

    /** Finds a single account by ID and owning user ID (ownership enforcement). */
    Optional<Account> findByIdAndUserId(UUID id, UUID userId);

    /** Acquires pessimistic write lock on an account row for concurrent transaction safety. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") UUID id);
}
