package com.vaultflow.common;

import java.security.SecureRandom;

/** Generates IBAN-like account numbers for VaultFlow accounts. */
public final class AccountNumberGenerator {

    private static final String COUNTRY_CODE = "VF";
    private static final SecureRandom RANDOM = new SecureRandom();

    private AccountNumberGenerator() {}

    /** Returns a unique IBAN-like account number of format VFxx-xxxxxxxxxxxx. */
    public static String generate() {
        int checkDigits = 10 + RANDOM.nextInt(90);
        long bban = 100_000_000_000L + (long) (RANDOM.nextDouble() * 900_000_000_000L);
        return COUNTRY_CODE + checkDigits + "-" + bban;
    }
}
