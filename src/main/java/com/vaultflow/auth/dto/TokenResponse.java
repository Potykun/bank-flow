package com.vaultflow.auth.dto;

public record TokenResponse(
        String accessToken,
        long expiresIn,
        String tokenType
) {
    public TokenResponse(String accessToken, long expiresIn) {
        this(accessToken, expiresIn, "Bearer");
    }
}
