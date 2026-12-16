package com.jewelwise.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        AuthService.SessionCreation created = authService.registerCustomer(request);
        attachSessionCookie(httpRequest, httpResponse, created.rawToken(), Duration.ofHours(72));
        return ResponseEntity.status(HttpStatus.CREATED).body(authPayload(created.user(), created.rawToken()));
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        AuthService.SessionCreation session = authService.login(request);
        attachSessionCookie(httpRequest, httpResponse, session.rawToken(), Duration.ofHours(72));
        return ResponseEntity.ok(authPayload(session.user(), session.rawToken()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        AuthenticatedUser current = AuthContext.getCurrentUser();
        if (current != null) {
            authService.revokeSessionById(current.sessionId());
        } else {
            String bearer = extractBearer(httpRequest);
            if (bearer != null) {
                authService.revokeSessionByRawToken(bearer);
            }
        }
        clearSessionCookie(httpRequest, httpResponse);
        return ResponseEntity.ok(Map.of("authenticated", false, "message", "Signed out cleanly."));
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me() {
        AuthenticatedUser current = AuthContext.getCurrentUser();
        if (current == null) {
            Map<String, Object> anon = new LinkedHashMap<>();
            anon.put("authenticated", false);
            anon.put("user", null);
            return ResponseEntity.ok(anon);
        }
        UserProfileResponse profile = authService.getProfile(current.userId());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("authenticated", true);
        payload.put("user", profile);
        return ResponseEntity.ok(payload);
    }

    @GetMapping("/bootstrap-status")
    public ResponseEntity<Map<String, Object>> bootstrapStatus() {
        boolean configured = authService.hasAnyAdmin();
        return ResponseEntity.ok(Map.of(
                "adminConfigured", configured,
                "bootstrapAllowed", !configured
        ));
    }

    @PostMapping("/bootstrap-admin")
    public ResponseEntity<Map<String, Object>> bootstrapAdmin(
            @Valid @RequestBody BootstrapAdminRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        AuthService.SessionCreation session = authService.bootstrapFirstAdmin(request);
        attachSessionCookie(httpRequest, httpResponse, session.rawToken(), Duration.ofHours(72));
        return ResponseEntity.status(HttpStatus.CREATED).body(authPayload(session.user(), session.rawToken()));
    }

    private Map<String, Object> authPayload(UserProfileResponse user, String rawToken) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("authenticated", true);
        body.put("user", user);
        body.put("accessToken", rawToken);
        return body;
    }

    private void attachSessionCookie(HttpServletRequest req, HttpServletResponse res, String token, Duration maxAge) {
        boolean isHttps = req.isSecure() || "https".equalsIgnoreCase(req.getHeader("X-Forwarded-Proto"));
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(AuthService.SESSION_COOKIE_NAME, token)
                .httpOnly(true)
                .path("/")
                .maxAge(maxAge);
        if (isHttps) {
            builder.secure(true).sameSite("None");
        } else {
            builder.secure(false).sameSite("Lax");
        }
        res.addHeader(HttpHeaders.SET_COOKIE, builder.build().toString());
    }

    private void clearSessionCookie(HttpServletRequest req, HttpServletResponse res) {
        boolean isHttps = req.isSecure() || "https".equalsIgnoreCase(req.getHeader("X-Forwarded-Proto"));
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(AuthService.SESSION_COOKIE_NAME, "")
                .httpOnly(true)
                .path("/")
                .maxAge(0);
        if (isHttps) {
            builder.secure(true).sameSite("None");
        } else {
            builder.secure(false).sameSite("Lax");
        }
        res.addHeader(HttpHeaders.SET_COOKIE, builder.build().toString());
    }

    private String extractBearer(HttpServletRequest req) {
        String header = req.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7).trim();
        }
        return null;
    }
}
