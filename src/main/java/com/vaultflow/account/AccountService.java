package com.vaultflow.account;

import com.vaultflow.account.dto.AccountResponse;
import com.vaultflow.account.dto.CreateAccountRequest;
import com.vaultflow.common.AccountNumberGenerator;
import com.vaultflow.common.SecurityUtils;
import com.vaultflow.exception.AccountNotFoundException;
import com.vaultflow.exception.UnauthorizedAccessException;
import com.vaultflow.user.User;
import com.vaultflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

/** Manages account lifecycle: creation, retrieval, and admin status changes. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final SecurityUtils securityUtils;

    /** Creates a new account with zero balance for the authenticated user. */
    @Transactional
    public AccountResponse createAccount(CreateAccountRequest request) {
        UUID userId = securityUtils.getCurrentUserId();
        User user = userRepository.getReferenceById(userId);
        Account account = Account.builder()
                .user(user)
                .accountNumber(AccountNumberGenerator.generate())
                .currency(request.currency())
                .balance(BigDecimal.ZERO)
                .status(AccountStatus.ACTIVE)
                .build();
        Account saved = accountRepository.save(account);
        log.info("Account created: {} for user: {}", saved.getAccountNumber(), userId);
        return toResponse(saved);
    }

    /** Returns a paginated list of accounts owned by the authenticated user. */
    @Transactional(readOnly = true)
    public Page<AccountResponse> getMyAccounts(Pageable pageable) {
        UUID userId = securityUtils.getCurrentUserId();
        return accountRepository.findByUserId(userId, pageable).map(this::toResponse);
    }

    /** Returns a single account by ID. Throws if account doesn't belong to current user. */
    @Transactional(readOnly = true)
    public AccountResponse getAccount(UUID accountId) {
        UUID userId = securityUtils.getCurrentUserId();
        Account account = accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> new AccountNotFoundException(accountId.toString()));
        return toResponse(account);
    }

    /** Blocks an account (admin only, ownership not checked). */
    @Transactional
    public AccountResponse blockAccount(UUID accountId) {
        Account account = findById(accountId);
        account.setStatus(AccountStatus.BLOCKED);
        log.info("Account blocked: {}", accountId);
        return toResponse(accountRepository.save(account));
    }

    /** Unblocks a blocked account (admin only). */
    @Transactional
    public AccountResponse unblockAccount(UUID accountId) {
        Account account = findById(accountId);
        account.setStatus(AccountStatus.ACTIVE);
        log.info("Account unblocked: {}", accountId);
        return toResponse(accountRepository.save(account));
    }

    /** Enforces ownership: returns account only if it belongs to current user. */
    @Transactional(readOnly = true)
    public Account getOwnedAccount(UUID accountId) {
        UUID userId = securityUtils.getCurrentUserId();
        return accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> new UnauthorizedAccessException(accountId.toString()));
    }

    // --- Internal helpers ---

    private Account findById(UUID accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId.toString()));
    }

    /** Maps Account entity to AccountResponse DTO. */
    public AccountResponse toResponse(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getCurrency(),
                account.getBalance(),
                account.getStatus(),
                account.getUser().getId(),
                account.getCreatedAt(),
                account.getUpdatedAt()
        );
    }
}
