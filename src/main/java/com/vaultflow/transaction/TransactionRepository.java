package com.vaultflow.transaction;

import com.vaultflow.account.Currency;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    /** Returns paginated transactions for a given account (as source or target), with optional filters. */
    @Query("""
            SELECT t FROM Transaction t
            WHERE (t.sourceAccount.id = :accountId OR t.targetAccount.id = :accountId)
              AND (:type IS NULL OR t.type = :type)
              AND (:from IS NULL OR t.createdAt >= :from)
              AND (:to IS NULL OR t.createdAt <= :to)
            """)
    Page<Transaction> findByAccountIdAndFilters(
            @Param("accountId") UUID accountId,
            @Param("type") TransactionType type,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable
    );
}
