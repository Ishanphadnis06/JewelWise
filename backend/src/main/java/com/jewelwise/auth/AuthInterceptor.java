package com.jewelwise.auth;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Locale;
import java.util.Set;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final AuthService authService;

    public AuthInterceptor(AuthService authService) {
        this.authService = authService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        AuthContext.clear();

        String rawToken = null;
        boolean authenticatedViaCookie = false;

        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            rawToken = authHeader.substring(7).trim();
        } else if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if (AuthService.SESSION_COOKIE_NAME.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    rawToken = cookie.getValue().trim();
                    authenticatedViaCookie = true;
                    break;
                }
            }
        }

        if (rawToken != null && !rawToken.isBlank()) {
            String method = request.getMethod() == null ? "GET" : request.getMethod().toUpperCase(Locale.ROOT);
            if (authenticatedViaCookie && !SAFE_METHODS.contains(method)) {
                String secFetchSite = request.getHeader("Sec-Fetch-Site");
                String requestedWith = request.getHeader("X-Requested-With");
                if ("cross-site".equalsIgnoreCase(secFetchSite) && !"XMLHttpRequest".equalsIgnoreCase(requestedWith)) {
                    throw new ForbiddenException("Cross-site state-changing cookie request rejected.");
                }
            }
            authService.authenticateRawToken(rawToken).ifPresent(AuthContext::set);
        }

        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AuthContext.clear();
    }
}
