package com.aegiscare.controller;

import com.aegiscare.security.CurrentUserService;
import com.aegiscare.service.AuthService;
import jakarta.validation.Valid;
import com.aegiscare.security.AttemptLimiter;
import com.aegiscare.security.AccessKeys;
import com.aegiscare.security.AuditTrail;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final CurrentUserService currentUser;

    private final AttemptLimiter limits;
    private final AccessKeys keys;
    private final AuditTrail audit;

    public AuthController(AttemptLimiter limits, AccessKeys keys, AuditTrail audit,
                          AuthService authService, CurrentUserService currentUser) {
        this.limits = limits;
        this.keys = keys;
        this.audit = audit;
        this.authService = authService;
        this.currentUser = currentUser;
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 320) String email,
            @NotBlank @Size(max = 72) String password, @Size(max = 6) String otp
    ) { }

    @PostMapping("/login")
    public AuthService.LoginResult login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        limits.check("login", request.email(), http.getRemoteAddr(), 12);
        try {
            return authService.login(request.email(), request.password(), request.otp());
        } catch (BadCredentialsException ex) {
            String key = keys.sign("login-failure/" + request.email().trim().toLowerCase(java.util.Locale.ROOT));
            audit.add(null, null, "SIGN_IN_FAILED", key, "DENIED");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Check your email, password and authenticator code");
        }
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() { authService.signOut(currentUser.userId()); }

    @GetMapping("/me")
    public AuthService.UserView me() {
        return authService.currentUser(currentUser.userId());
    }
}
