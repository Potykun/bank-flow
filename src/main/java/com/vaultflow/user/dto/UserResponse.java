package com.vaultflow.user.dto;

import com.vaultflow.user.UserRole;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String email,
        String fullName,
        UserRole role,
        boolean isActive,
        Instant createdAt
) {}
