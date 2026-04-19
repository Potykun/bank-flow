package com.vaultflow.account;

import com.vaultflow.account.dto.AccountResponse;
import com.vaultflow.account.dto.CreateAccountRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Accounts", description = "Account management")
public class AccountController {

    private final AccountService accountService;

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a new account for the authenticated user")
    public AccountResponse createAccount(@Valid @RequestBody CreateAccountRequest request) {
        return accountService.createAccount(request);
    }

    @GetMapping("/accounts")
    @Operation(summary = "List all accounts for the authenticated user")
    public Page<AccountResponse> getMyAccounts(@PageableDefault(size = 20) Pageable pageable) {
        return accountService.getMyAccounts(pageable);
    }

    @GetMapping("/accounts/{id}")
    @Operation(summary = "Get a specific account by ID (must be owned by caller)")
    public AccountResponse getAccount(@PathVariable UUID id) {
        return accountService.getAccount(id);
    }

    @PatchMapping("/admin/accounts/{id}/block")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Block an account (admin only)")
    public AccountResponse blockAccount(@PathVariable UUID id) {
        return accountService.blockAccount(id);
    }

    @PatchMapping("/admin/accounts/{id}/unblock")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Unblock an account (admin only)")
    public AccountResponse unblockAccount(@PathVariable UUID id) {
        return accountService.unblockAccount(id);
    }
}
