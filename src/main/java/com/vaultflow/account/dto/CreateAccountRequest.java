package com.vaultflow.account.dto;

import com.vaultflow.account.Currency;
import jakarta.validation.constraints.NotNull;

public record CreateAccountRequest(
        @NotNull Currency currency
) {}
