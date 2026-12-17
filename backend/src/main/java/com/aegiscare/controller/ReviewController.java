package com.aegiscare.controller;

import com.aegiscare.repository.TriageSessionRepository;
import com.aegiscare.security.CurrentUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/emergency/reviews")
public class ReviewController {
    private final TriageSessionRepository sessions;
    private final CurrentUserService user;

    public ReviewController(TriageSessionRepository sessions, CurrentUserService user) {
        this.sessions = sessions;
        this.user = user;
    }

    public record Search(@Min(0) @Max(1000000) int page,
                         @NotNull @Pattern(regexp = "open|waiting|acknowledged|resolved") String state,
                         @NotNull @Size(max = 64) String query) { }
    public record Results(List<TriageSessionRepository.ReviewRow> items, long total, int pages) { }

    // Keep the patient reference out of the request URL.
    @PostMapping("/search")
    public Results search(@Valid @RequestBody Search search) {
        var result = sessions.searchReviews(user.hospitalScope(), search.state(), search.query().trim(),
                PageRequest.of(search.page(), 10));
        return new Results(result.getContent(), result.getTotalElements(), result.getTotalPages());
    }

    public record Update(@NotNull @Pattern(regexp = "acknowledged|resolved") String status) { }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CLINICIAN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void transition(@PathVariable String id, @Valid @RequestBody Update update) {
        var session = sessions.lockReview(user.hospitalScope(), id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found"));
        boolean waiting = "escalated".equals(session.getStatus()) || "active".equals(session.getStatus());
        if (waiting && "acknowledged".equals(update.status())) {
            session.acknowledge(user.userId());
        } else if ("acknowledged".equals(session.getStatus()) && "resolved".equals(update.status())) {
            session.resolve(user.userId());
        } else {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Review status changed. Refresh the queue.");
        }
    }
}
