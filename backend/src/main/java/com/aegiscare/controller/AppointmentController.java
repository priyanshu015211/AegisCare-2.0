package com.aegiscare.controller;

import com.aegiscare.repository.AppointmentRepository;
import com.aegiscare.security.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/coordination/appointments")
public class AppointmentController {
    private final AppointmentRepository appointments;
    private final CurrentUserService user;

    private final Clock clock;

    public AppointmentController(AppointmentRepository appointments, CurrentUserService user, Clock clock) {
        this.clock = clock;
        this.appointments = appointments;
        this.user = user;
    }

    public record Schedule(List<AppointmentRepository.Visit> items, long total, int pages, Instant serverTime) { }

    @GetMapping
    public Schedule schedule(@RequestParam(defaultValue = "0") int page) {
        if (page < 0 || page > 1_000_000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page");
        }
        var result = appointments.schedule(user.hospitalScope(), PageRequest.of(page, 8));
        return new Schedule(result.getContent(), result.getTotalElements(), result.getTotalPages(), clock.instant());
    }

    public record Change(@NotNull @Pattern(regexp = "pending|confirmed") String previous,
                         @NotNull @Pattern(regexp = "confirmed|completed|cancelled") String status) { }

    @PatchMapping("/{id}")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@PathVariable String id, @Valid @RequestBody Change request) {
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
        visit.setStatus(request.status());
    }
}
