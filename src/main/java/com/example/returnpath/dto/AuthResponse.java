
package com.example.returnpath.dto;

public class AuthResponse {

    private Long id;
    private String name;
    private String email;
    private String role;
    private String message;

    public AuthResponse(
            Long id,
            String name,
            String email,
            String role,
            String message) {

        this.id = id;
        this.name = name;
        this.email = email;
        this.role = role;
        this.message = message;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getRole() {
        return role;
    }

    public String getMessage() {
        return message;
    }
}
