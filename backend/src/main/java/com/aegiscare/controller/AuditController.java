package com.aegiscare.controller;

import com.aegiscare.security.AuditTrail;
import com.aegiscare.security.CurrentUserService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/audit")
public class AuditController {
    private final AuditTrail trail;
    private final CurrentUserService user;

    public AuditController(AuditTrail trail, CurrentUserService user) {
        this.trail = trail;
        this.user = user;
    }

    @GetMapping
    public List<AuditTrail.Event> recent(@RequestParam(required = false) Long before) {
        return trail.recent(user.hospitalScope(), before == null ? Long.MAX_VALUE : before);
    }

    @GetMapping("/verify")
    @PreAuthorize("hasRole('ADMIN')")
    public AuditTrail.Check verify() { return trail.verify(); }
}
