package com.lifora.api.security;

public record AuthUser(Long id, String email, String role, boolean viaCookie) {
    public boolean isAdmin() {
        return "ADMIN".equalsIgnoreCase(role);
    }
}
