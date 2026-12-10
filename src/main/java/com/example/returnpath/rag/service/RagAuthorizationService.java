package com.example.returnpath.rag.service;

import com.example.returnpath.entity.User;
import com.example.returnpath.repository.UserRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

/**
 * Validates administrator authorization using ReturnPath's existing User repository and roles.
 */
@Service
public class RagAuthorizationService {

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public RagAuthorizationService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User requireAdmin(String authorizationHeader, Long userIdHeader, String userEmailHeader) {
        User user = resolveAuthenticatedUser(authorizationHeader, userIdHeader, userEmailHeader);

        if (user.getRole() == null || !"ADMIN".equalsIgnoreCase(user.getRole().trim())) {
            throw new RagForbiddenException(
                    "Administrator role required to upload, ingest, or delete knowledge-base documents."
            );
        }
        return user;
    }

    private User resolveAuthenticatedUser(String authorizationHeader, Long userIdHeader, String userEmailHeader) {
        if (authorizationHeader != null && authorizationHeader.startsWith("Basic ")) {
            return authenticateBasic(authorizationHeader);
        }

        if (userIdHeader == null && (userEmailHeader == null || userEmailHeader.isBlank())) {
            throw new RagUnauthorizedException(
                    "Authentication required. Please log in as an administrator."
            );
        }

        User user = null;
        if (userIdHeader != null) {
            user = userRepository.findById(userIdHeader)
                    .orElseThrow(() -> new RagUnauthorizedException("Invalid user credentials."));
            if (userEmailHeader != null && !userEmailHeader.isBlank()
                    && !user.getEmail().equalsIgnoreCase(userEmailHeader.trim())) {
                throw new RagUnauthorizedException("User identity mismatch.");
            }
        } else {
            String normalizedEmail = userEmailHeader.trim().toLowerCase();
            user = userRepository.findByEmail(normalizedEmail)
                    .orElseThrow(() -> new RagUnauthorizedException("Invalid user credentials."));
        }

        return user;
    }

    private User authenticateBasic(String authorizationHeader) {
        try {
            String encoded = authorizationHeader.substring("Basic ".length()).trim();
            String decoded = new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
            int separatorIndex = decoded.indexOf(':');
            if (separatorIndex <= 0) {
                throw new RagUnauthorizedException("Invalid Basic authentication header.");
            }

            String email = decoded.substring(0, separatorIndex).trim().toLowerCase();
            String rawPassword = decoded.substring(separatorIndex + 1);

            Optional<User> userOpt = userRepository.findByEmail(email);
            if (userOpt.isEmpty() || !passwordEncoder.matches(rawPassword, userOpt.get().getPassword())) {
                throw new RagUnauthorizedException("Invalid email or password.");
            }
            return userOpt.get();
        } catch (IllegalArgumentException ex) {
            throw new RagUnauthorizedException("Malformed Basic authentication header.");
        }
    }
}
