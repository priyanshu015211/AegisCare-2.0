package com.aegiscare.controller;

import com.aegiscare.repository.AppointmentRepository;
import com.aegiscare.security.CurrentUserService;
import com.aegiscare.security.AuditTrail;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/coordination/appointments")
public class AppointmentController {
    private final AppointmentRepository appointments;
    private final AuditTrail audit;
    private final CurrentUserService user;

    private final Clock clock;
    private final JdbcTemplate db;

    public AppointmentController(AuditTrail audit, AppointmentRepository appointments, CurrentUserService user, Clock clock, JdbcTemplate db) {
        this.db = db;
        this.clock = clock;
        this.appointments = appointments;
        this.user = user;
        this.audit = audit;
    }

    public record Schedule(List<AppointmentRepository.Visit> items, long total, int pages, Instant serverTime) { }

    private Schedule auditedPage(org.springframework.data.domain.Page<AppointmentRepository.Visit> result, String action) {
        var actor = user.account();
        for (var item : result.getContent()) {
            audit.add(actor.getId(), actor.getHospitalId(), action, item.getId(), "READ");
        }
        return new Schedule(result.getContent(), result.getTotalElements(), result.getTotalPages(), clock.instant());
    }

    @GetMapping
    @Transactional
    public Schedule schedule(@RequestParam(defaultValue = "0") int page) {
        if (page < 0 || page > 1_000_000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page");
        }
        var result = appointments.schedule(user.hospitalScope(), PageRequest.of(page, 8));
        return auditedPage(result, "SCHEDULE_READ");
    }

    public record Search(@NotNull @Size(max = 64) String reference, @Min(0) @Max(1000000) int page) { }

    @PostMapping("/history/search")
    @Transactional
    public Schedule history(@RequestBody @Valid Search search) {
        var result = appointments.history(user.hospitalScope(), search.reference().trim(), PageRequest.of(search.page(), 8));
        return auditedPage(result, "HISTORY_READ");
    }

    public record Change(@NotNull @Pattern(regexp = "pending|confirmed") String previous,
                         @NotNull @Pattern(regexp = "confirmed|completed|cancelled") String status,
                         @Pattern(regexp = "patient_request|clinic_change|entered_in_error|unspecified") String reason) { }

    @PatchMapping("/{id}")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@PathVariable String id, @Valid @RequestBody Change request) {
        if ("completed".equals(request.status()) && user.account().getRole() == com.aegiscare.security.UserRole.RECEPTIONIST) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Reception cannot complete a visit.");
        }
        var visit = appointments.lockVisit(user.hospitalScope(), id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Appointment not found"));
        boolean allowed = switch (request.previous()) {
            case "pending" -> !"completed".equals(request.status());
            case "confirmed" -> !"confirmed".equals(request.status());
            default -> false;
        };
        if (!request.previous().equals(visit.getStatus()) || !allowed) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Check the appointment status and refresh.");
        }
        if ("completed".equals(request.status()) && (visit.getScheduledAt() == null
                || visit.getScheduledAt().isAfter(clock.instant()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This visit cannot be completed before its scheduled start.");
        }
        String reason = switch (request.status()) {
            case "completed" -> "visit_finished";
            case "confirmed" -> "booking_confirmed";
            default -> request.reason() == null ? "unspecified" : request.reason();
        };
        db.update("""
                insert into appointment_changes(id, appointment_id, actor_id, previous_status, next_status, reason, changed_ms)
                values (?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID().toString(), id, user.userId(), request.previous(), request.status(),
                reason, clock.millis());
        visit.setStatus(request.status());
        audit.change(user.account(), visit.getHospitalId(), "VISIT_" + request.status().toUpperCase(java.util.Locale.ROOT), id);
    }
}
