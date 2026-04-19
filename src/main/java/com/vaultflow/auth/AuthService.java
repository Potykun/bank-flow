package com.vaultflow.auth;

import com.vaultflow.auth.dto.LoginRequest;
import com.vaultflow.auth.dto.TokenResponse;
import com.vaultflow.user.User;
import com.vaultflow.user.UserRepository;
import com.vaultflow.user.UserRole;
import com.vaultflow.user.dto.RegisterRequest;
import com.vaultflow.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Handles user registration and authentication. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    /** Registers a new user, fails fast if email already exists. */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        log.info("Registering user: {}", request.email());
        if (userRepository.existsByEmail(request.email())) {
            throw new IllegalArgumentException("Email already registered: " + request.email());
        }
        User user = User.builder()
                .email(request.email())
                .password(passwordEncoder.encode(request.password()))
                .fullName(request.fullName())
                .role(UserRole.USER)
                .isActive(true)
                .build();
        User saved = userRepository.save(user);
        log.info("User registered: {}", saved.getId());
        return toResponse(saved);
    }

    /** Authenticates user credentials and returns a signed JWT. */
    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        log.info("Login attempt: {}", request.email());
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new BadCredentialsException("Invalid credentials");
        }
        if (!user.isActive()) {
            throw new BadCredentialsException("Account is disabled");
        }
        String token = jwtService.generateToken(user);
        log.info("Login successful: {}", user.getId());
        return new TokenResponse(token, jwtService.getExpirationMs());
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.isActive(),
                user.getCreatedAt()
        );
    }
}
