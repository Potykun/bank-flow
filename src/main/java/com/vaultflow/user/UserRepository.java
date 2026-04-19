package com.vaultflow.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    /** Finds a user by their email address. */
    Optional<User> findByEmail(String email);

    /** Returns true if a user with the given email exists. */
    boolean existsByEmail(String email);
}
