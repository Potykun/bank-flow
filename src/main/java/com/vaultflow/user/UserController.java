package com.vaultflow.user;

import com.vaultflow.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "Admin", description = "Admin-only user management")
public class UserController {

    private final UserRepository userRepository;

    @GetMapping("/users")
    @Operation(summary = "List all users (admin only, paginated)")
    public Page<UserResponse> listUsers(@PageableDefault(size = 20) Pageable pageable) {
        Page<User> page = userRepository.findAll(pageable);
        List<UserResponse> responses = page.getContent().stream()
                .map(u -> new UserResponse(u.getId(), u.getEmail(), u.getFullName(),
                        u.getRole(), u.isActive(), u.getCreatedAt()))
                .toList();
        return new PageImpl<>(responses, pageable, page.getTotalElements());
    }
}
