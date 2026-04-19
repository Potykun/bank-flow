package com.vaultflow.account.dto;

import com.vaultflow.account.AccountStatus;
import com.vaultflow.account.Currency;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AccountResponse(
        UUID id,
        String accountNumber,
        Currency currency,
        BigDecimal balance,
        AccountStatus status,
        UUID userId,
        Instant createdAt,
        Instant updatedAt
) {}
