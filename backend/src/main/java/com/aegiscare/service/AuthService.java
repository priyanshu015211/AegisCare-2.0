package com.aegiscare.service;

import com.aegiscare.config.DeploymentPolicy;
import com.aegiscare.entity.UserAccount;
import com.aegiscare.repository.UserAccountRepository;
import com.aegiscare.security.AccessKeys;
import com.aegiscare.security.AuditTrail;
import com.aegiscare.security.JwtTokenService;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static java.nio.charset.StandardCharsets.UTF_8;
import java.util.UUID;

@Service
public class AuthService {
    private final UserAccountRepository accounts;
    private final PasswordEncoder passwords;
    private final JwtTokenService tokens;
    private final AuditTrail audit;
    private final AccessKeys keys;
    private final boolean hosted;
    private final String dummyHash;

    public AuthService(AuditTrail audit, UserAccountRepository accounts, PasswordEncoder passwords,
                       JwtTokenService tokens, AccessKeys keys, Environment env) {
        this.accounts = accounts;
        this.audit = audit;
        this.passwords = passwords;
        this.tokens = tokens;
        this.keys = keys;
        this.hosted = DeploymentPolicy.hosted(env);
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public LoginResult login(String email, String password, String otp) {
        UserAccount account = checkPassword(email, password);
        if (account.getAuthenticator() != null) {
            long step = keys.acceptedStep(account.getId(), account.getAuthenticator(), otp, account.getLastStep());
            if (step < 0) throw denied();
            account.setLastStep(step);
        } else if (hosted) {
            // Legacy staff must verify their mailbox and enroll using password recovery.
            throw denied();
        }
        return issue(account);
    }

    UserAccount checkPassword(String email, String password) {
        UserAccount account = accounts.findLockedByEmailIgnoreCase(email.trim()).orElse(null);
        String stored = account == null || !account.isEnabled() ? dummyHash : account.getPasswordHash();
        if (password.getBytes(UTF_8).length > 72 || !passwords.matches(password, stored)
                || account == null || !account.isEnabled() || account.isPendingInvite()) throw denied();
        return account;
    }

    private BadCredentialsException denied() { return new BadCredentialsException("Staff verification failed"); }

    LoginResult issue(UserAccount account) {
        audit.change(account, account.getHospitalId(), "SIGNED_IN", account.getId());
        var issued = tokens.issue(account);
        return new LoginResult(issued.accessToken(), issued.expiresIn(), UserView.from(account));
    }

    @Transactional(readOnly = true)
    public UserView currentUser(String userId) {
        return accounts.findById(userId).filter(UserAccount::isEnabled).map(UserView::from)
                .orElseThrow(this::denied);
    }

    @Transactional
    public void signOut(String userId) {
        UserAccount account = accounts.findLockedById(userId).orElseThrow();
        account.revokeSessions();
        audit.change(account, account.getHospitalId(), "SIGNED_OUT_ALL", userId);
    }

    public record LoginResult(String accessToken, long expiresIn, UserView user) { }
    public record UserView(String id, String email, String fullName, String role, String hospitalId) {
        public static UserView from(UserAccount account) {
            return new UserView(account.getId(), account.getEmail(), account.getFullName(),
                    account.getRole().name(), account.getHospitalId());
        }
    }
}
