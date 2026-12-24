package com.aegiscare.controller;

import com.aegiscare.entity.UserAccount;
import com.aegiscare.repository.HospitalRepository;
import com.aegiscare.repository.UserAccountRepository;
import com.aegiscare.security.AuditTrail;
import com.aegiscare.security.CurrentUserService;
import com.aegiscare.security.UserRole;
import com.aegiscare.service.StaffAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {
    private final UserAccountRepository accounts;
    private final HospitalRepository hospitals;
    private final CurrentUserService user;
    private final StaffAccess access;
    private final AuditTrail audit;

    public AdminUserController(UserAccountRepository accounts, HospitalRepository hospitals,
                               CurrentUserService user, StaffAccess access, AuditTrail audit) {
        this.accounts = accounts;
        this.hospitals = hospitals;
        this.user = user;
        this.access = access;
        this.audit = audit;
    }

    public record Invitation(@NotBlank @Email @Size(max=320) String email,
                             @NotBlank @Size(min=2,max=120) String fullName,
                             @NotNull UserRole role, @NotBlank @Size(max=255) String hospitalId) {}
    public record RoleChange(@NotNull UserRole role) {}
    public record UserSummary(String id, String email, String fullName, String role,
                              String hospitalId, boolean enabled, String createdAt, boolean pending, boolean enrolled) {}

    @GetMapping
    public List<UserSummary> list() {
        boolean network = user.isAdmin();
        return (network ? accounts.findAllByOrderByCreatedAtDesc()
                : accounts.findByHospitalIdOrderByCreatedAtDesc(user.requireHospitalId())).stream()
                .filter(account -> network || account.getRole() != UserRole.ADMIN)
                .map(AdminUserController::summary).toList();
    }

    private void checkGrant(UserRole role, String site) {
        if (role == UserRole.ADMIN || (!user.isAdmin()
                && (role == UserRole.CLINIC_ADMIN || !user.requireHospitalId().equals(site)))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Choose a permitted role at your clinic");
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserSummary create(@Valid @RequestBody Invitation request) {
        checkGrant(request.role(), request.hospitalId());
        if (!hospitals.existsById(request.hospitalId())) throw missing();
        return summary(access.invite(request.email().trim().toLowerCase(Locale.ROOT), request.fullName().trim(),
                request.role(), request.hospitalId(), user.userId()));
    }

    private ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Account or clinic unavailable");
    }

    private UserAccount target(String id) {
        var actor = user.account();
        if (actor.getId().equals(id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot change your own access");
        return accounts.findLockedById(id).filter(a -> a.getRole() != UserRole.ADMIN)
                .filter(a -> actor.getRole() == UserRole.ADMIN || (a.getRole() != UserRole.CLINIC_ADMIN
                        && user.requireHospitalId().equals(a.getHospitalId()))).orElseThrow(this::missing);
    }

    @PatchMapping("/{id}/disable")
    @Transactional
    public UserSummary disable(@PathVariable String id) {
        var account = target(id);
        access.invalidate(account);
        account.setEnabled(false);
        account.setPendingInvite(false);
        audit.change(user.account(), account.getHospitalId(), "ACCOUNT_DISABLED", id);
        return summary(account);
    }

    @PatchMapping("/{id}/revoke")
    @Transactional
    public UserSummary revoke(@PathVariable String id) {
        var account = target(id);
        account.revokeSessions();
        audit.change(user.account(), account.getHospitalId(), "SESSIONS_REVOKED", id);
        return summary(account);
    }

    @PatchMapping("/{id}/role")
    @Transactional
    public UserSummary role(@PathVariable String id, @RequestBody @Valid RoleChange input) {
        var account = target(id);
        checkGrant(input.role(), account.getHospitalId());
        if (!account.isEnabled() || account.getRole() == input.role()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Select a new role for active staff");
        }
        String action = "ROLE_" + account.getRole() + "_TO_" + input.role();
        account.setRole(input.role());
        account.revokeSessions();
        audit.change(user.account(), account.getHospitalId(), action, id);
        return summary(account);
    }

    private static UserSummary summary(UserAccount account) {
        return new UserSummary(account.getId(), account.getEmail(), account.getFullName(),
                account.getRole().name(), account.getHospitalId(), account.isEnabled(), account.getCreatedAt().toString(),
                account.isPendingInvite(), account.getAuthenticator() != null);
    }
}
