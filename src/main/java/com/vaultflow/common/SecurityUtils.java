package com.vaultflow.common;

import com.vaultflow.user.User;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Spring-managed component to extract current authenticated user from security context. */
@Component
public class SecurityUtils {

    /** Returns the UUID of the currently authenticated user. */
    public UUID getCurrentUserId() {
        User user = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return user.getId();
    }

    /** Returns the currently authenticated User principal. */
    public User getCurrentUser() {
        return (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
}
