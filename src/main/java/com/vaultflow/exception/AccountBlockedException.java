package com.vaultflow.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.FORBIDDEN)
public class AccountBlockedException extends RuntimeException {

    public AccountBlockedException(String accountNumber) {
        super("Account " + accountNumber + " is blocked or closed");
    }
}
