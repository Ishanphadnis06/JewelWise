package com.jewelwise;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class HelloController {

    private final JdbcTemplate jdbc;

    public HelloController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/health")
    public ResponseEntity<Map<String, Object>> checkHealth() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("service", "JewelWise Backend");
        try {
            Integer productCount = jdbc.queryForObject("SELECT COUNT(*) FROM products WHERE is_available = TRUE", Integer.class);
            payload.put("status", "UP");
            payload.put("database", "connected");
            payload.put("availableProducts", productCount != null ? productCount : 0);
            return ResponseEntity.ok(payload);
        } catch (Exception ex) {
            payload.put("status", "DEGRADED");
            payload.put("database", "error");
            payload.put("message", ex.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(payload);
        }
    }
}
