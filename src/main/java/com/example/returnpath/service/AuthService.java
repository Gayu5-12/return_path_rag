
package com.example.returnpath.service;

import com.example.returnpath.dto.AuthResponse;
import com.example.returnpath.dto.LoginRequest;
import com.example.returnpath.dto.SignupRequest;
import com.example.returnpath.entity.User;
import com.example.returnpath.repository.UserRepository;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;

    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();

    public AuthService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    // CUSTOMER SIGNUP
    public AuthResponse signup(SignupRequest request) {

        if (request.getName() == null || request.getName().isBlank()
                || request.getEmail() == null || request.getEmail().isBlank()
                || request.getPassword() == null || request.getPassword().isBlank()) {

            throw new IllegalArgumentException("All fields are required");
        }

        String email = request.getEmail().trim().toLowerCase();

        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email already registered");
        }

        if (request.getPassword().length() < 8) {
            throw new IllegalArgumentException(
                    "Password must contain at least 8 characters");
        }

        User user = new User();

        user.setName(request.getName().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.getPassword()));

        // Public registration always creates USER accounts
        user.setRole("USER");

        User savedUser = userRepository.save(user);

        return new AuthResponse(
                savedUser.getId(),
                savedUser.getName(),
                savedUser.getEmail(),
                "USER",
                "Registration successful"
        );
    }

    // COMMON LOGIN FOR ADMIN AND USER
    public AuthResponse login(LoginRequest request) {

        User user = validateCredentials(request);

        String role = user.getRole();

        if (role == null ||
                (!"USER".equalsIgnoreCase(role)
                && !"ADMIN".equalsIgnoreCase(role))) {

            throw new IllegalArgumentException(
                    "Invalid account role. Please contact administrator.");
        }

        return new AuthResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                role.toUpperCase(),
                "Login successful"
        );
    }

    // OLD USER LOGIN METHOD - KEPT FOR COMPATIBILITY
    public AuthResponse userLogin(LoginRequest request) {

        User user = validateCredentials(request);

        if (!"USER".equalsIgnoreCase(user.getRole())) {
            throw new IllegalArgumentException(
                    "This account is not registered as a customer account");
        }

        return new AuthResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                "USER",
                "User login successful"
        );
    }

    // OLD ADMIN LOGIN METHOD - KEPT FOR COMPATIBILITY
    public AuthResponse adminLogin(LoginRequest request) {

        User user = validateCredentials(request);

        if (!"ADMIN".equalsIgnoreCase(user.getRole())) {
            throw new IllegalArgumentException(
                    "Access denied. Admin account required.");
        }

        return new AuthResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                "ADMIN",
                "Admin login successful"
        );
    }

    // COMMON EMAIL AND PASSWORD VALIDATION
    private User validateCredentials(LoginRequest request) {

        if (request.getEmail() == null || request.getEmail().isBlank()
                || request.getPassword() == null
                || request.getPassword().isBlank()) {

            throw new IllegalArgumentException(
                    "Email and password are required");
        }

        String email = request.getEmail().trim().toLowerCase();

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Invalid email or password"));

        if (!passwordEncoder.matches(
                request.getPassword(),
                user.getPassword())) {

            throw new IllegalArgumentException(
                    "Invalid email or password");
        }

        return user;
    }
}
