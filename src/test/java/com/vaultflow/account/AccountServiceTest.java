package com.vaultflow.account;

import com.vaultflow.common.SecurityUtils;
import com.vaultflow.exception.AccountNotFoundException;
import com.vaultflow.exception.UnauthorizedAccessException;
import com.vaultflow.user.User;
import com.vaultflow.user.UserRepository;
import com.vaultflow.user.UserRole;
import com.vaultflow.account.dto.CreateAccountRequest;
import com.vaultflow.account.dto.AccountResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock private AccountRepository accountRepository;
    @Mock private UserRepository userRepository;
    @Mock private SecurityUtils securityUtils;

    @InjectMocks private AccountService accountService;

    private UUID userId;
    private UUID accountId;
    private User user;
    private Account account;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        accountId = UUID.randomUUID();

        user = User.builder()
                .id(userId).email("test@test.com").password("enc")
                .fullName("Test").role(UserRole.USER).isActive(true).build();

        account = Account.builder()
                .id(accountId).user(user).accountNumber("VF10-111111111111")
                .currency(Currency.USD).balance(BigDecimal.ZERO)
                .status(AccountStatus.ACTIVE)
                .createdAt(Instant.now()).updatedAt(Instant.now()).build();
    }

    @Test
    void createAccount_success() {
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(userRepository.getReferenceById(userId)).thenReturn(user);
        when(accountRepository.save(any())).thenReturn(account);

        AccountResponse result = accountService.createAccount(new CreateAccountRequest(Currency.USD));

        assertThat(result.currency()).isEqualTo(Currency.USD);
        assertThat(result.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(result.balance()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void getMyAccounts_returnsPaginatedResults() {
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        PageRequest pageable = PageRequest.of(0, 10);
        when(accountRepository.findByUserId(userId, pageable))
                .thenReturn(new PageImpl<>(List.of(account)));

        Page<AccountResponse> result = accountService.getMyAccounts(pageable);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).accountNumber()).isEqualTo("VF10-111111111111");
    }

    @Test
    void getAccount_notOwned_throwsAccountNotFoundException() {
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.getAccount(accountId))
                .isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    void getAccount_success() {
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.of(account));

        AccountResponse result = accountService.getAccount(accountId);

        assertThat(result.id()).isEqualTo(accountId);
    }

    @Test
    void blockAccount_success() {
        when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));
        when(accountRepository.save(any())).thenReturn(account);

        accountService.blockAccount(accountId);

        assertThat(account.getStatus()).isEqualTo(AccountStatus.BLOCKED);
    }

    @Test
    void unblockAccount_success() {
        account.setStatus(AccountStatus.BLOCKED);
        when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));
        when(accountRepository.save(any())).thenReturn(account);

        accountService.unblockAccount(accountId);

        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void getOwnedAccount_wrongOwner_throwsUnauthorizedAccessException() {
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(accountRepository.findByIdAndUserId(accountId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.getOwnedAccount(accountId))
                .isInstanceOf(UnauthorizedAccessException.class);
    }
}
