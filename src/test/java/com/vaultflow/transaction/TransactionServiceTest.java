package com.vaultflow.transaction;

import com.vaultflow.account.Account;
import com.vaultflow.account.AccountRepository;
import com.vaultflow.account.AccountStatus;
import com.vaultflow.account.Currency;
import com.vaultflow.common.SecurityUtils;
import com.vaultflow.exception.AccountBlockedException;
import com.vaultflow.exception.InsufficientFundsException;
import com.vaultflow.exception.UnauthorizedAccessException;
import com.vaultflow.transaction.dto.*;
import com.vaultflow.user.User;
import com.vaultflow.user.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock private TransactionRepository transactionRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private SecurityUtils securityUtils;

    @InjectMocks private TransactionService transactionService;

    private UUID userId;
    private UUID accountId;
    private Account account;
    private User user;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        accountId = UUID.randomUUID();

        user = User.builder()
                .id(userId)
                .email("test@example.com")
                .password("encoded")
                .fullName("Test User")
                .role(UserRole.USER)
                .isActive(true)
                .build();

        account = Account.builder()
                .id(accountId)
                .user(user)
                .accountNumber("VF10-100000000001")
                .currency(Currency.USD)
                .balance(new BigDecimal("1000.00"))
                .status(AccountStatus.ACTIVE)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }

    // ======================== DEPOSIT ========================

    @Test
    void deposit_success() {
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.of(account));
        when(transactionRepository.save(any())).thenReturn(buildTx(TransactionType.DEPOSIT, TransactionStatus.COMPLETED, account, null));

        TransactionResponse result = transactionService.deposit(new DepositRequest(accountId, new BigDecimal("200.00")));

        assertThat(result.type()).isEqualTo(TransactionType.DEPOSIT);
        assertThat(result.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(account.getBalance()).isEqualByComparingTo("1200.00");
    }

    @Test
    void deposit_blockedAccount_throwsAccountBlockedException() {
        account.setStatus(AccountStatus.BLOCKED);
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> transactionService.deposit(new DepositRequest(accountId, BigDecimal.ONE)))
                .isInstanceOf(AccountBlockedException.class);
    }

    @Test
    void deposit_wrongOwner_throwsUnauthorizedAccessException() {
        when(securityUtils.getCurrentUserId()).thenReturn(UUID.randomUUID());
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> transactionService.deposit(new DepositRequest(accountId, BigDecimal.ONE)))
                .isInstanceOf(UnauthorizedAccessException.class);
    }

    // ======================== WITHDRAW ========================

    @Test
    void withdraw_success() {
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.of(account));
        when(transactionRepository.save(any())).thenReturn(buildTx(TransactionType.WITHDRAWAL, TransactionStatus.COMPLETED, account, null));

        transactionService.withdraw(new WithdrawRequest(accountId, new BigDecimal("500.00")));

        assertThat(account.getBalance()).isEqualByComparingTo("500.00");
    }

    @Test
    void withdraw_insufficientFunds_throwsInsufficientFundsException() {
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> transactionService.withdraw(
                new WithdrawRequest(accountId, new BigDecimal("9999.00"))))
                .isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void withdraw_blockedAccount_throwsAccountBlockedException() {
        account.setStatus(AccountStatus.BLOCKED);
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> transactionService.withdraw(new WithdrawRequest(accountId, BigDecimal.ONE)))
                .isInstanceOf(AccountBlockedException.class);
    }

    @Test
    void withdraw_exactBalance_succeeds() {
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.of(account));
        when(transactionRepository.save(any())).thenReturn(buildTx(TransactionType.WITHDRAWAL, TransactionStatus.COMPLETED, account, null));

        transactionService.withdraw(new WithdrawRequest(accountId, new BigDecimal("1000.00")));

        assertThat(account.getBalance()).isEqualByComparingTo("0.00");
    }

    // ======================== TRANSFER ========================

    @Test
    void transfer_success() {
        UUID targetId = UUID.randomUUID();
        Account target = Account.builder()
                .id(targetId).user(user).accountNumber("VF11-200000000002")
                .currency(Currency.USD).balance(new BigDecimal("0.00"))
                .status(AccountStatus.ACTIVE).build();

        UUID firstId = accountId.compareTo(targetId) < 0 ? accountId : targetId;
        UUID secondId = accountId.compareTo(targetId) < 0 ? targetId : accountId;
        Account firstAcc = firstId.equals(accountId) ? account : target;
        Account secondAcc = firstId.equals(accountId) ? target : account;

        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(accountRepository.findByIdForUpdate(firstId)).thenReturn(Optional.of(firstAcc));
        when(accountRepository.findByIdForUpdate(secondId)).thenReturn(Optional.of(secondAcc));
        when(transactionRepository.save(any())).thenReturn(buildTx(TransactionType.TRANSFER, TransactionStatus.COMPLETED, account, target));

        transactionService.transfer(new TransferRequest(accountId, targetId, new BigDecimal("300.00"), "test"));

        assertThat(account.getBalance()).isEqualByComparingTo("700.00");
        assertThat(target.getBalance()).isEqualByComparingTo("300.00");
    }

    @Test
    void transfer_sameAccount_throwsIllegalArgumentException() {
        when(securityUtils.getCurrentUserId()).thenReturn(userId);

        assertThatThrownBy(() -> transactionService.transfer(
                new TransferRequest(accountId, accountId, BigDecimal.ONE, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void transfer_sourceInsufficientFunds_throwsInsufficientFundsException() {
        UUID targetId = UUID.randomUUID();
        Account target = Account.builder()
                .id(targetId).user(user).accountNumber("VF11-X")
                .currency(Currency.USD).balance(BigDecimal.ZERO)
                .status(AccountStatus.ACTIVE).build();

        UUID firstId = accountId.compareTo(targetId) < 0 ? accountId : targetId;
        UUID secondId = accountId.compareTo(targetId) < 0 ? targetId : accountId;
        Account firstAcc = firstId.equals(accountId) ? account : target;
        Account secondAcc = firstId.equals(accountId) ? target : account;

        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(accountRepository.findByIdForUpdate(firstId)).thenReturn(Optional.of(firstAcc));
        when(accountRepository.findByIdForUpdate(secondId)).thenReturn(Optional.of(secondAcc));

        assertThatThrownBy(() -> transactionService.transfer(
                new TransferRequest(accountId, targetId, new BigDecimal("5000.00"), null)))
                .isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void transfer_targetBlocked_throwsAccountBlockedException() {
        UUID targetId = UUID.randomUUID();
        Account target = Account.builder()
                .id(targetId).user(user).accountNumber("VF11-X")
                .currency(Currency.USD).balance(BigDecimal.ZERO)
                .status(AccountStatus.BLOCKED).build();

        UUID firstId = accountId.compareTo(targetId) < 0 ? accountId : targetId;
        UUID secondId = accountId.compareTo(targetId) < 0 ? targetId : accountId;
        Account firstAcc = firstId.equals(accountId) ? account : target;
        Account secondAcc = firstId.equals(accountId) ? target : account;

        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(accountRepository.findByIdForUpdate(firstId)).thenReturn(Optional.of(firstAcc));
        when(accountRepository.findByIdForUpdate(secondId)).thenReturn(Optional.of(secondAcc));

        assertThatThrownBy(() -> transactionService.transfer(
                new TransferRequest(accountId, targetId, new BigDecimal("100.00"), null)))
                .isInstanceOf(AccountBlockedException.class);
    }

    // ======================== Helpers ========================

    private Transaction buildTx(TransactionType type, TransactionStatus status, Account source, Account target) {
        return Transaction.builder()
                .id(UUID.randomUUID())
                .sourceAccount(source)
                .targetAccount(target)
                .amount(new BigDecimal("100.00"))
                .currency(Currency.USD)
                .type(type)
                .status(status)
                .createdAt(Instant.now())
                .build();
    }
}
