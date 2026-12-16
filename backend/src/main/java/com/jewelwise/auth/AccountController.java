package com.jewelwise.auth;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/account")
public class AccountController {

    private final AuthService authService;

    public AccountController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/profile")
    public ResponseEntity<UserProfileResponse> getMyProfile() {
        AuthenticatedUser user = AuthContext.requireAuthenticated();
        return ResponseEntity.ok(authService.getProfile(user.userId()));
    }

    @PutMapping("/profile")
    public ResponseEntity<UserProfileResponse> updateMyProfile(@Valid @RequestBody UpdateProfileRequest request) {
        AuthenticatedUser user = AuthContext.requireAuthenticated();
        return ResponseEntity.ok(authService.updateProfile(user.userId(), request));
    }

    @PutMapping("/password")
    public ResponseEntity<Map<String, String>> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        AuthenticatedUser user = AuthContext.requireAuthenticated();
        authService.changePassword(user.userId(), user.sessionId(), request);
        return ResponseEntity.ok(Map.of("message", "Password updated successfully."));
    }
}
