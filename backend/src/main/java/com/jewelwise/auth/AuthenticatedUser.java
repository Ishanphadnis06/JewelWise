package com.jewelwise.auth;

public record AuthenticatedUser(
        long userId,
        String email,
        String fullName,
        UserRole role,
        String sessionId
) {
    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }
}
