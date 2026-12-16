package com.jewelwise.auth;

public enum UserRole {
    CUSTOMER,
    ADMIN;

    public static UserRole fromString(String raw) {
        if (raw != null && raw.trim().equalsIgnoreCase("ADMIN")) {
            return ADMIN;
        }
        return CUSTOMER;
    }
}
