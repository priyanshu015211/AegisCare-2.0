package com.aegiscare.service;

import com.aegiscare.entity.UserAccount;
import com.aegiscare.repository.UserAccountRepository;
import com.aegiscare.security.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import static java.nio.charset.StandardCharsets.UTF_8;

@Service
public class StaffAccess {
    private final AccessKeys keys;
    private final AccessDelivery mail;
    private final UserAccountRepository accounts;
    private final AuthService auth;
    private final PasswordEncoder passwords;
    private final JdbcTemplate db;
    private final AuditTrail audit;
    private final Clock clock;

    public StaffAccess(AccessKeys keys, AccessDelivery mail, UserAccountRepository accounts,
                       AuthService auth, PasswordEncoder passwords, JdbcTemplate db, AuditTrail audit, Clock clock) {
        this.keys = keys;
        this.mail = mail;
        this.accounts = accounts;
        this.auth = auth;
        this.passwords = passwords;
        this.db = db;
        this.audit = audit;
        this.clock = clock;
    }

    public record Setup(String exchange, String secret) {}
    public record Result(AuthService.LoginResult session, List<String> recoveryCodes) {}
    private record Ticket(UserAccount account, String digest, String cipher) {}

    @Transactional
    public void provisionFirst(String email) {
        if (email == null || email.length() > 320 || !email.matches("[^\\s@<>]+@[^\\s@<>]+")) {
            throw new IllegalArgumentException("Provide a single operator mailbox.");
        }
        db.queryForObject("select marker from access_guards where guard_name='provision' for update", Integer.class);
        if (accounts.count() != 0) {
            throw new IllegalStateException("An account already exists. Use mailbox recovery.");
        }
        invite(email.toLowerCase(java.util.Locale.ROOT), "Network operator", UserRole.ADMIN, null, null);
    }

    @Transactional
    public UserAccount invite(String email, String name, UserRole role, String site, String actor) {
        if (accounts.existsByEmailIgnoreCase(email)) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Cannot issue this invitation. Check the address or contact a network administrator.");
        var account = new UserAccount();
        account.setEmail(email);
        account.setFullName(name);
        account.setRole(role);
        account.setHospitalId(site);
        account.setPasswordHash(passwords.encode(keys.randomCode(32)));
        account.setEnabled(false);
        account.setPendingInvite(true);
        account = accounts.saveAndFlush(account);
        send(account);
        audit.add(actor, site, "INVITE_" + role.name(), account.getId(), "SENT");
        return account;
    }

    @Transactional
    public void requestReset(String email) {
        accounts.findLockedByEmailIgnoreCase(email.trim())
                .filter(a -> a.isEnabled() || a.isPendingInvite()).ifPresent(this::send);
    }

    private void send(UserAccount account) {
        String id = account.getId();
        String code = keys.randomCode(32);
        boolean reset = account.getAuthenticator() != null;
        db.update("delete from access_tickets where account_id=?", id);
        db.update("insert into access_tickets(account_id,code_digest,purpose,expires_ms) values(?,?,?,?)",
                id, keys.sign("ticket/" + code), "MAIL", clock.millis() + 1_200_000);
        mail.send(account.getEmail(), code, reset);
        audit.add(null, account.getHospitalId(), "ACCESS_MAIL", id, "SENT");
    }

    private ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired verification. Request a fresh code.");
    }

    private Ticket ticket(String code, String purpose) {
        String digest = keys.sign("ticket/" + code);
        var ids = db.queryForList("select account_id from access_tickets where code_digest=?", String.class, digest);
        if (ids.isEmpty()) throw invalid();
        var account = accounts.findLockedById(ids.getFirst())
                .filter(a -> a.isEnabled() || a.isPendingInvite()).orElseThrow(this::invalid);
        return db.query("""
                select setup_cipher from access_tickets where account_id=? and code_digest=?
                and purpose=? and expires_ms>? for update
                """, (rs, row) -> new Ticket(account, digest, rs.getString(1)),
                account.getId(), digest, purpose, clock.millis()).stream().findFirst().orElseThrow(this::invalid);
    }

    @Transactional
    public Setup prepare(String code) {
        var ticket = ticket(code, "MAIL");
        var account = ticket.account();
        String secret = account.getAuthenticator() == null ? keys.newAuthenticator() : null;
        String exchange = keys.randomCode(32);
        db.update("""
                update access_tickets set code_digest=?, purpose='CONFIRM', setup_cipher=?, expires_ms=?
                where code_digest=?
                """, keys.sign("ticket/" + exchange), secret == null ? null : keys.seal(account.getId(), secret),
                clock.millis() + 600_000, ticket.digest());
        return new Setup(exchange, secret);
    }

    @Transactional
    public Result finish(String exchange, String password, String otp) {
        if (password.getBytes(UTF_8).length > 72) throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Password cannot exceed 72 UTF-8 bytes.");
        Ticket ticket = ticket(exchange, "CONFIRM");
        var account = ticket.account();
        String id = account.getId();
        boolean enroll = account.getAuthenticator() == null;
        String cipher = enroll ? ticket.cipher() : account.getAuthenticator();
        long step = keys.acceptedStep(id, cipher, otp, account.getLastStep());
        if (step < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Use a fresh six-digit code from your authenticator.");
        List<String> backups = new ArrayList<>();
        if (enroll) {
            account.setAuthenticator(cipher);
            db.update("delete from recovery_keys where account_id=?", id);
            for (int i = 0; i < 5; i++) {
                String key = keys.randomCode(18);
                db.update("insert into recovery_keys(account_id, code_digest) values (?,?)", id,
                        keys.sign("recovery/" + id + "/" + key));
                backups.add(key);
            }
        }
        account.setLastStep(step);
        account.setPasswordHash(passwords.encode(password));
        account.setEnabled(true);
        account.setPendingInvite(false);
        account.setVerifiedMs(clock.millis());
        account.revokeSessions();
        db.update("delete from access_tickets where account_id=?", id);
        audit.change(account, account.getHospitalId(), enroll ? "MFA_ENROLLED" : "PASSWORD_RESET", id);
        return new Result(auth.issue(account), backups);
    }

    @Transactional
    public void replaceDevice(String email, String password, String recoveryCode) {
        var account = auth.checkPassword(email, password);
        String id = account.getId();
        if (db.update("delete from recovery_keys where account_id=? and code_digest=?", id,
                keys.sign("recovery/" + id + "/" + recoveryCode)) != 1) throw invalid();
        invalidate(account);
        account.setAuthenticator(null);
        account.setLastStep(-1);
        account.setEnabled(false);
        account.setPendingInvite(true);
        send(account);
        audit.change(account, account.getHospitalId(), "DEVICE_REPLACEMENT", id);
    }

    @Transactional
    public void invalidate(UserAccount account) {
        account.revokeSessions();
        db.update("delete from access_tickets where account_id=?", account.getId());
        db.update("delete from recovery_keys where account_id=?", account.getId());
    }
}
