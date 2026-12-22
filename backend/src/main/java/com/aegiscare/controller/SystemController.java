package com.aegiscare.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/system")
public class SystemController {
    @Value("${aegiscare.runtime:development}") private String runtime;
    private final JdbcTemplate jdbcTemplate;
    private final ApplicationAvailability availability;
    @Value("${aegiscare.storage.mode:unknown}") private String storageMode;
    @Value("${aegiscare.storage.detail:}") private String storageDetail;

    public SystemController(JdbcTemplate jdbcTemplate, ApplicationAvailability availability) {
        this.jdbcTemplate = jdbcTemplate;
        this.availability = availability;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        boolean connected;
        try {
            connected = Integer.valueOf(1).equals(jdbcTemplate.queryForObject("SELECT 1", Integer.class));
        } catch (Exception ex) {
            connected = false;
        }
        // HTTP can accept requests before the bootstrap and demo data runners finish.
        boolean ready = connected && availability.getReadinessState() == ReadinessState.ACCEPTING_TRAFFIC;
        return ResponseEntity.status(ready ? 200 : 503).body(Map.of(
                "environment", runtime,
                "status", !connected ? "degraded" : ready ? "ok" : "unavailable",
                "storage", Map.of("mode", storageMode, "detail", storageDetail, "connected", connected)));
    }
}
