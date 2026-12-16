package com.jewelwise.auth;

public final class AuthContext {

    private static final ThreadLocal<AuthenticatedUser> CURRENT = new ThreadLocal<>();

    private AuthContext() {}

    public static void set(AuthenticatedUser user) {
        if (user == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(user);
        }
    }

    public static AuthenticatedUser getCurrentUser() {
        return CURRENT.get();
    }

    public static AuthenticatedUser requireAuthenticated() {
        AuthenticatedUser user = CURRENT.get();
        if (user == null) {
            throw new UnauthorizedException("Please sign in to access this resource.");
        }
        return user;
    }

    public static AuthenticatedUser requireAdmin() {
        AuthenticatedUser user = requireAuthenticated();
        if (!user.isAdmin()) {
            throw new ForbiddenException("Administrator privileges are required for this action.");
        }
        return user;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
