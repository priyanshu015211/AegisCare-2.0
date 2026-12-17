package com.aegiscare.controller;

import com.aegiscare.repository.TriageSessionRepository;
import com.aegiscare.security.CurrentUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {
    private final TriageSessionRepository sessions;
    private final CurrentUserService currentUser;
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneOffset.UTC);

    public AnalyticsController(TriageSessionRepository sessions, CurrentUserService currentUser) {
        this.sessions = sessions;
        this.currentUser = currentUser;
    }

    @GetMapping("/volume-trend")
    public List<Map<String, Object>> volumeTrend() {
        Instant now = Instant.now();
        Instant first = now.truncatedTo(ChronoUnit.HOURS).minus(23, ChronoUnit.HOURS);
        Map<Instant, Long> counts = new LinkedHashMap<>();
        for (int i = 0; i < 24; i++) counts.put(first.plus(i, ChronoUnit.HOURS), 0L);
        for (Instant start : sessions.startsInWindow(currentUser.hospitalScope(), first, now)) {
            counts.merge(start.truncatedTo(ChronoUnit.HOURS), 1L, Long::sum);
        }
        return counts.entrySet().stream().map(entry -> Map.<String, Object>of(
                "hour", HOUR.format(entry.getKey()), "bucket_start", entry.getKey().toString(),
                "patients", entry.getValue())).toList();
    }

    // Retain the original endpoint name for existing clients. This is a severity distribution.
    @GetMapping("/escalation-frequency")
    public Map<String, Long> escalationFrequency() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String level : List.of("Low", "Medium", "High", "Critical")) counts.put(level, 0L);
        for (var row : sessions.totals(currentUser.hospitalScope())) {
            String key = switch (row.getLevel()) {
                case "low" -> "Low";
                case "medium" -> "Medium";
                case "high" -> "High";
                case "critical" -> "Critical";
                case null, default -> "Unknown";
            };
            counts.merge(key, row.getTotal(), Long::sum);
        }
        return counts;
    }
}
