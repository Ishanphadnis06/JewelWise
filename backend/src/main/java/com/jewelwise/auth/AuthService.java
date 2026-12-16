package com.jewelwise.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class AuthService {

    public static final String SESSION_COOKIE_NAME = "jw_session";
    private static final int SESSION_TTL_HOURS = 72;

    private final JdbcTemplate jdbc;

    public AuthService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record SessionCreation(UserProfileResponse user, String rawToken, Instant expiresAt) {}

    @Transactional
    public SessionCreation registerCustomer(RegisterRequest req) {
        String email = normalizeEmail(req.email());
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE LOWER(email) = ?", Integer.class, email);
        if (exists != null && exists > 0) {
            throw new IllegalStateException("An account with this email address already exists.");
        }

        String hash = PasswordHasher.hashPassword(req.password());
        String phone = req.phone() == null ? "" : req.phone().trim();
        String fullName = req.fullName().trim();

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    """
                    INSERT INTO users (full_name, email, phone, password_hash, role, is_active)
                    VALUES (?, ?, ?, ?, 'CUSTOMER', TRUE)
                    """,
                    Statement.RETURN_GENERATED_KEYS
            );
            ps.setString(1, fullName);
            ps.setString(2, email);
            ps.setString(3, phone.isEmpty() ? null : phone);
            ps.setString(4, hash);
            return ps;
        }, keyHolder);

        long userId = extractInsertedUserId(keyHolder, email);
        UserProfileResponse profile = getProfile(userId);
        return createSession(userId, UserRole.CUSTOMER, profile);
    }

    @Transactional
    public SessionCreation login(LoginRequest req) {
        String email = normalizeEmail(req.email());
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT user_id, password_hash, role, is_active FROM users WHERE LOWER(email) = ?",
                email
        );
        if (rows.isEmpty()) {
            throw new UnauthorizedException("Invalid email or password.");
        }

        Map<String, Object> row = rows.get(0);
        String storedHash = Objects.toString(row.get("password_hash"), "");
        if (!PasswordHasher.verifyPassword(req.password(), storedHash)) {
            throw new UnauthorizedException("Invalid email or password.");
        }

        boolean active = row.get("is_active") instanceof Boolean b ? b : ((Number) row.get("is_active")).intValue() != 0;
        if (!active) {
            throw new ForbiddenException("This account has been deactivated. Please contact support.");
        }

        long userId = ((Number) row.get("user_id")).longValue();
        UserRole role = UserRole.fromString(Objects.toString(row.get("role"), "CUSTOMER"));
        UserProfileResponse profile = getProfile(userId);
        return createSession(userId, role, profile);
    }

    @Transactional
    public synchronized SessionCreation bootstrapFirstAdmin(BootstrapAdminRequest req) {
        if (hasAnyAdmin()) {
            throw new IllegalStateException("An administrator account is already configured. Please sign in with admin credentials.");
        }

        String email = normalizeEmail(req.email());
        Integer emailCount = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE LOWER(email) = ?", Integer.class, email);
        if (emailCount != null && emailCount > 0) {
            throw new IllegalStateException("This email is already registered as a customer account. Use a dedicated admin email.");
        }

        String hash = PasswordHasher.hashPassword(req.password());
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    """
                    INSERT INTO users (full_name, email, password_hash, role, is_active)
                    VALUES (?, ?, ?, 'ADMIN', TRUE)
                    """,
                    Statement.RETURN_GENERATED_KEYS
            );
            ps.setString(1, req.fullName().trim());
            ps.setString(2, email);
            ps.setString(3, hash);
            return ps;
        }, keyHolder);

        long userId = extractInsertedUserId(keyHolder, email);
        UserProfileResponse profile = getProfile(userId);
        return createSession(userId, UserRole.ADMIN, profile);
    }

    @Transactional
    public void ensureAdminFromEnvironment(String rawEmail, String rawPassword) {
        if (rawEmail == null || rawEmail.isBlank() || rawPassword == null || rawPassword.isBlank()) {
            return;
        }
        String email = normalizeEmail(rawEmail);
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE LOWER(email) = ?", Integer.class, email);
        if (existing != null && existing > 0) {
            jdbc.update("UPDATE users SET role = 'ADMIN', is_active = TRUE WHERE LOWER(email) = ?", email);
            return;
        }
        String hash = PasswordHasher.hashPassword(rawPassword);
        jdbc.update(
                """
                INSERT INTO users (full_name, email, password_hash, role, is_active)
                VALUES ('JewelWise Administrator', ?, ?, 'ADMIN', TRUE)
                """,
                email, hash
        );
    }

    public boolean hasAnyAdmin() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE UPPER(role) = 'ADMIN'", Integer.class);
        return count != null && count > 0;
    }

    public SessionCreation createSession(long userId, UserRole role, UserProfileResponse profile) {
        String rawToken = PasswordHasher.generateOpaqueToken();
        String tokenHash = PasswordHasher.sha256Hex(rawToken);
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        Instant expiresAt = Instant.now().plus(SESSION_TTL_HOURS, ChronoUnit.HOURS);

        jdbc.update(
                """
                INSERT INTO user_sessions (session_id, user_id, token_hash, role, expires_at, revoked)
                VALUES (?, ?, ?, ?, ?, FALSE)
                """,
                sessionId, userId, tokenHash, role.name(), Timestamp.from(expiresAt)
        );
        return new SessionCreation(profile, rawToken, expiresAt);
    }

    public Optional<AuthenticatedUser> authenticateRawToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        String hash = PasswordHasher.sha256Hex(rawToken.trim());
        List<AuthenticatedUser> rows = jdbc.query(
                """
                SELECT s.session_id, s.expires_at, s.revoked,
                       u.user_id, u.email, u.full_name, u.role, u.is_active
                FROM user_sessions s
                JOIN users u ON u.user_id = s.user_id
                WHERE s.token_hash = ?
                """,
                (rs, rowNum) -> {
                    boolean revoked = rs.getBoolean("revoked");
                    boolean active = rs.getBoolean("is_active");
                    Timestamp expiresAt = rs.getTimestamp("expires_at");
                    if (revoked || !active || expiresAt == null || expiresAt.toInstant().isBefore(Instant.now())) {
                        return null;
                    }
                    return new AuthenticatedUser(
                            rs.getLong("user_id"),
                            rs.getString("email"),
                            rs.getString("full_name"),
                            UserRole.fromString(rs.getString("role")),
                            rs.getString("session_id")
                    );
                },
                hash
        );
        return rows.stream().filter(Objects::nonNull).findFirst();
    }

    @Transactional
    public void revokeSessionById(String sessionId) {
        if (sessionId != null && !sessionId.isBlank()) {
            jdbc.update("UPDATE user_sessions SET revoked = TRUE WHERE session_id = ?", sessionId);
        }
    }

    @Transactional
    public void revokeSessionByRawToken(String rawToken) {
        if (rawToken != null && !rawToken.isBlank()) {
            String hash = PasswordHasher.sha256Hex(rawToken.trim());
            jdbc.update("UPDATE user_sessions SET revoked = TRUE WHERE token_hash = ?", hash);
        }
    }

    public UserProfileResponse getProfile(long userId) {
        List<UserProfileResponse> rows = jdbc.query(
                """
                SELECT user_id, full_name, email, phone, role, default_address, city, state, pincode,
                       preferred_material, preferred_category, preferred_outfit, preferred_type,
                       preferred_budget, is_active, created_at
                FROM users WHERE user_id = ?
                """,
                this::mapProfile,
                userId
        );
        return rows.stream().findFirst()
                .orElseThrow(() -> new NoSuchElementException("User account was not found."));
    }

    @Transactional
    public UserProfileResponse updateProfile(long userId, UpdateProfileRequest req) {
        BigDecimal budget = req.preferredBudget();
        if (budget != null && budget.compareTo(BigDecimal.ZERO) <= 0) {
            budget = null;
        }
        jdbc.update(
                """
                UPDATE users
                SET full_name = ?, phone = ?, default_address = ?, city = ?, state = ?, pincode = ?,
                    preferred_material = ?, preferred_category = ?, preferred_outfit = ?, preferred_type = ?,
                    preferred_budget = ?, updated_at = CURRENT_TIMESTAMP
                WHERE user_id = ?
                """,
                req.fullName().trim(),
                blankToNull(req.phone()),
                blankToNull(req.defaultAddress()),
                blankToNull(req.city()),
                blankToNull(req.state()),
                blankToNull(req.pincode()),
                blankToNull(req.preferredMaterial()),
                blankToNull(req.preferredCategory()),
                blankToNull(req.preferredOutfit()),
                blankToNull(req.preferredType()),
                budget,
                userId
        );
        return getProfile(userId);
    }

    @Transactional
    public void changePassword(long userId, String currentSessionId, ChangePasswordRequest req) {
        List<String> hashes = jdbc.query(
                "SELECT password_hash FROM users WHERE user_id = ?",
                (rs, rowNum) -> rs.getString("password_hash"),
                userId
        );
        if (hashes.isEmpty() || !PasswordHasher.verifyPassword(req.currentPassword(), hashes.get(0))) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }
        String newHash = PasswordHasher.hashPassword(req.newPassword());
        jdbc.update("UPDATE users SET password_hash = ?, updated_at = CURRENT_TIMESTAMP WHERE user_id = ?", newHash, userId);
        if (currentSessionId != null && !currentSessionId.isBlank()) {
            jdbc.update("UPDATE user_sessions SET revoked = TRUE WHERE user_id = ? AND session_id <> ?", userId, currentSessionId);
        }
    }

    private UserProfileResponse mapProfile(ResultSet rs, int rowNum) throws SQLException {
        Timestamp ts = rs.getTimestamp("created_at");
        return new UserProfileResponse(
                rs.getLong("user_id"),
                rs.getString("full_name"),
                rs.getString("email"),
                rs.getString("phone"),
                rs.getString("role"),
                rs.getString("default_address"),
                rs.getString("city"),
                rs.getString("state"),
                rs.getString("pincode"),
                rs.getString("preferred_material"),
                rs.getString("preferred_category"),
                rs.getString("preferred_outfit"),
                rs.getString("preferred_type"),
                rs.getBigDecimal("preferred_budget"),
                rs.getBoolean("is_active"),
                ts != null ? ts.toInstant().toString() : ""
        );
    }

    private long extractInsertedUserId(KeyHolder keyHolder, String email) {
        if (keyHolder != null) {
            List<Map<String, Object>> keyList = keyHolder.getKeyList();
            if (!keyList.isEmpty()) {
                Map<String, Object> first = keyList.get(0);
                for (Map.Entry<String, Object> entry : first.entrySet()) {
                    if (entry.getValue() instanceof Number num) {
                        String col = entry.getKey() == null ? "" : entry.getKey().toLowerCase(Locale.ROOT);
                        if ("user_id".equals(col) || "generated_key".equals(col) || "id".equals(col) || first.size() == 1) {
                            return num.longValue();
                        }
                    }
                }
            }
        }
        return findUserIdByEmail(email);
    }

    private long findUserIdByEmail(String email) {
        Long id = jdbc.queryForObject("SELECT user_id FROM users WHERE LOWER(email) = ?", Long.class, email);
        if (id == null) {
            throw new IllegalStateException("Unable to load registered account.");
        }
        return id;
    }

    private String normalizeEmail(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    private String blankToNull(String val) {
        return (val == null || val.isBlank()) ? null : val.trim();
    }
}
