package com.aegiscare.controller;

import com.aegiscare.security.AttemptLimiter;
import com.aegiscare.security.AuditTrail;
import com.aegiscare.service.StaffAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import jakarta.annotation.PreDestroy;

@RestController
@RequestMapping("/api/v1/auth")
public class RecoveryController {
    private final AttemptLimiter limits;
    private final StaffAccess access;
    private final AuditTrail audit;
    private final ThreadPoolTaskExecutor worker = new ThreadPoolTaskExecutor();

    public RecoveryController(AttemptLimiter limits, StaffAccess access, AuditTrail audit) {
        this.limits = limits;
        this.access = access;
        this.audit = audit;
        worker.setCorePoolSize(1);
        worker.setMaxPoolSize(2);
        worker.setQueueCapacity(50);
        worker.setThreadNamePrefix("access-mail-");
        worker.initialize();
    }

    @PreDestroy
    void stop() { worker.shutdown(); }

    public record MailRequest(@NotBlank @Email @Size(max=320) String email) {}
    public record Code(@NotBlank @Size(max=100) String code) {}
    public record Confirm(@NotBlank @Size(max=100) String exchange,
                          @NotBlank @Size(min=12,max=72) String password,
                          @NotBlank @Pattern(regexp="[0-9]{6}") String otp) {}
    public record Replacement(@NotBlank @Email @Size(max=320) String email,
                              @NotBlank @Size(max=72) String password,
                              @NotBlank @Size(max=80) String recoveryCode) {}

    @PostMapping("/request-reset")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void request(@RequestBody @Valid MailRequest input, HttpServletRequest http) {
        limits.check("reset", input.email(), http.getRemoteAddr(), 3);
        try {
            worker.execute(() -> {
                try { access.requestReset(input.email()); }
                catch (RuntimeException ex) { audit.add(null, null, "ACCESS_MAIL", null, "FAILED"); }
            });
        } catch (TaskRejectedException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Try again later.");
        }
    }

    @PostMapping("/prepare")
    public StaffAccess.Setup prepare(@RequestBody @Valid Code input, HttpServletRequest http) {
        limits.check("open", input.code(), http.getRemoteAddr(), 6);
        return access.prepare(input.code());
    }

    @PostMapping("/finish")
    public StaffAccess.Result finish(@RequestBody @Valid Confirm input, HttpServletRequest http) {
        limits.check("finish", input.exchange(), http.getRemoteAddr(), 6);
        return access.finish(input.exchange(), input.password(), input.otp());
    }

    @PostMapping("/replace-device")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void replace(@RequestBody @Valid Replacement input, HttpServletRequest http) {
        limits.check("replace", input.email(), http.getRemoteAddr(), 5);
        try {
            access.replaceDevice(input.email(), input.password(), input.recoveryCode());
        } catch (BadCredentialsException | ResponseStatusException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to replace device. Check details or contact support.");
        }
    }
}
