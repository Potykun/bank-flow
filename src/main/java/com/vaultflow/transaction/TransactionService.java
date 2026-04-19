package com.vaultflow.transaction;

import com.vaultflow.account.Account;
import com.vaultflow.account.AccountRepository;
import com.vaultflow.account.AccountStatus;
import com.vaultflow.common.SecurityUtils;
import com.vaultflow.exception.AccountBlockedException;
import com.vaultflow.exception.AccountNotFoundException;
import com.vaultflow.exception.InsufficientFundsException;
import com.vaultflow.exception.UnauthorizedAccessException;
import com.vaultflow.transaction.dto.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Core financial transaction service.
 * All balance-mutating operations run inside REPEATABLE_READ transactions.
 * Transfer locking uses ascending UUID order to prevent deadlocks.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final SecurityUtils securityUtils;

    /** Deposits the specified amount into the target account owned by the caller. */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public TransactionResponse deposit(DepositRequest request) {
        UUID userId = securityUtils.getCurrentUserId();
        log.info("Deposit START — accountId: {}, amount: {}, userId: {}", request.accountId(), request.amount(), userId);

        Account account = lockAccount(request.accountId());
        enforceOwnership(account, userId, request.accountId());
        enforceActive(account);

        account.setBalance(account.getBalance().add(request.amount()));
        accountRepository.save(account);

        Transaction tx = Transaction.builder()
                .targetAccount(account)
                .amount(request.amount())
                .currency(account.getCurrency())
                .type(TransactionType.DEPOSIT)
                .status(TransactionStatus.COMPLETED)
                .build();

        Transaction saved = transactionRepository.save(tx);
        log.info("Deposit DONE — txId: {}, accountId: {}", saved.getId(), request.accountId());
        return toResponse(saved);
    }

    /** Withdraws the specified amount from the source account owned by the caller. */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public TransactionResponse withdraw(WithdrawRequest request) {
        UUID userId = securityUtils.getCurrentUserId();
        log.info("Withdraw START — accountId: {}, amount: {}, userId: {}", request.accountId(), request.amount(), userId);

        Account account = lockAccount(request.accountId());
        enforceOwnership(account, userId, request.accountId());
        enforceActive(account);

        if (account.getBalance().compareTo(request.amount()) < 0) {
            throw new InsufficientFundsException(account.getAccountNumber());
        }

        account.setBalance(account.getBalance().subtract(request.amount()));
        accountRepository.save(account);

        Transaction tx = Transaction.builder()
                .sourceAccount(account)
                .amount(request.amount())
                .currency(account.getCurrency())
                .type(TransactionType.WITHDRAWAL)
                .status(TransactionStatus.COMPLETED)
                .build();

        Transaction saved = transactionRepository.save(tx);
        log.info("Withdraw DONE — txId: {}, accountId: {}", saved.getId(), request.accountId());
        return toResponse(saved);
    }

    /**
     * Transfers amount between two accounts.
     * Locks accounts in ascending UUID order to prevent deadlock.
     * Entire operation runs in REPEATABLE_READ.
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public TransactionResponse transfer(TransferRequest request) {
        UUID userId = securityUtils.getCurrentUserId();
        log.info("Transfer START — from: {}, to: {}, amount: {}, userId: {}",
                request.sourceAccountId(), request.targetAccountId(), request.amount(), userId);

        if (request.sourceAccountId().equals(request.targetAccountId())) {
            throw new IllegalArgumentException("Source and target accounts must be different");
        }

        // Lock in ascending UUID order to prevent deadlock on concurrent reverse transfers
        List<UUID> sortedIds = List.of(request.sourceAccountId(), request.targetAccountId())
                .stream()
                .sorted(Comparator.naturalOrder())
                .toList();

        Account first = lockAccount(sortedIds.get(0));
        Account second = lockAccount(sortedIds.get(1));

        Account source = first.getId().equals(request.sourceAccountId()) ? first : second;
        Account target = first.getId().equals(request.targetAccountId()) ? first : second;

        enforceOwnership(source, userId, request.sourceAccountId());
        enforceActive(source);
        enforceActive(target);

        if (source.getBalance().compareTo(request.amount()) < 0) {
            throw new InsufficientFundsException(source.getAccountNumber());
        }

        source.setBalance(source.getBalance().subtract(request.amount()));
        target.setBalance(target.getBalance().add(request.amount()));
        accountRepository.save(source);
        accountRepository.save(target);

        Transaction tx = Transaction.builder()
                .sourceAccount(source)
                .targetAccount(target)
                .amount(request.amount())
                .currency(source.getCurrency())
                .type(TransactionType.TRANSFER)
                .status(TransactionStatus.COMPLETED)
                .description(request.description())
                .build();

        Transaction saved = transactionRepository.save(tx);
        log.info("Transfer DONE — txId: {}, from: {}, to: {}", saved.getId(), request.sourceAccountId(), request.targetAccountId());
        return toResponse(saved);
    }

    /** Returns a single transaction by ID; verifies caller owns at least one side of it. */
    @Transactional(readOnly = true)
    public TransactionResponse getTransaction(UUID transactionId) {
        UUID userId = securityUtils.getCurrentUserId();
        Transaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new AccountNotFoundException("Transaction not found: " + transactionId));
        enforceTransactionOwnership(tx, userId);
        return toResponse(tx);
    }

    /** Returns paginated, filtered transaction history for an account belonging to the caller. */
    @Transactional(readOnly = true)
    public Page<TransactionResponse> getHistory(UUID accountId, TransactionType type,
                                                Instant from, Instant to, Pageable pageable) {
        UUID userId = securityUtils.getCurrentUserId();
        accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> new UnauthorizedAccessException(accountId.toString()));
        return transactionRepository.findByAccountIdAndFilters(accountId, type, from, to, pageable)
                .map(this::toResponse);
    }

    // --- Internal helpers ---

    private Account lockAccount(UUID accountId) {
        return accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId.toString()));
    }

    private void enforceOwnership(Account account, UUID userId, UUID accountId) {
        if (!account.getUser().getId().equals(userId)) {
            throw new UnauthorizedAccessException(accountId.toString());
        }
    }

    private void enforceActive(Account account) {
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new AccountBlockedException(account.getAccountNumber());
        }
    }

    private void enforceTransactionOwnership(Transaction tx, UUID userId) {
        boolean sourceOwned = tx.getSourceAccount() != null
                && tx.getSourceAccount().getUser().getId().equals(userId);
        boolean targetOwned = tx.getTargetAccount() != null
                && tx.getTargetAccount().getUser().getId().equals(userId);
        if (!sourceOwned && !targetOwned) {
            throw new UnauthorizedAccessException(tx.getId().toString());
        }
    }

    /** Maps Transaction entity to TransactionResponse DTO. */
    private TransactionResponse toResponse(Transaction tx) {
        return new TransactionResponse(
                tx.getId(),
                tx.getSourceAccount() != null ? tx.getSourceAccount().getId() : null,
                tx.getTargetAccount() != null ? tx.getTargetAccount().getId() : null,
                tx.getAmount(),
                tx.getCurrency().name(),
                tx.getType(),
                tx.getStatus(),
                tx.getDescription(),
                tx.getCreatedAt()
        );
    }
}
