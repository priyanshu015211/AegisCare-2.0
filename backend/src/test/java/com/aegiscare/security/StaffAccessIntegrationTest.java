package com.aegiscare.security;

import com.aegiscare.entity.UserAccount;
import com.aegiscare.repository.UserAccountRepository;
import com.aegiscare.service.AuthService;
import com.aegiscare.service.StaffAccess;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class StaffAccessIntegrationTest {
    static final String EMAIL = "invited@example.test";
    static final String PASS = "Synthetic-password-2026!";
    static final Instant START = Instant.parse("2026-12-21T05:01:00Z");

    static class CapturedMail extends AccessDelivery {
        String code;
        CapturedMail(Environment env) { super(env); }
        @Override public void send(String recipient, String ticket, boolean reset) { code = ticket; }
    }
    @TestConfiguration
    static class Fixtures {
        @Bean @Primary CapturedMail captured(Environment env) { return new CapturedMail(env); }
        @Bean @Primary Clock fixed() { return Clock.fixed(START, ZoneOffset.UTC); }
    }

    @Autowired CapturedMail mail;
    @Autowired AuthService auth;
    @Autowired StaffAccess access;
    @Autowired AuditTrail audit;
    @Autowired JdbcTemplate db;
    @Autowired UserAccountRepository accounts;
    @Autowired AttemptLimiter limiter;
    @Autowired AccessKeys keys;

    @Test
    void hostedSessionsRequireTheirOwnEnvironmentAndAnEnrolledAccount() {
        var account = invite();
        account.setEnabled(true);
        accounts.saveAndFlush(account);
        var env = new org.springframework.mock.env.MockEnvironment().withProperty("aegiscare.runtime", "staging");
        env.setActiveProfiles("staging");
        var converter = new AccountAwareJwtAuthenticationConverter(accounts, env);
        var token = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("fixture")
                .header("alg", "HS256").subject(account.getId()).claim("userId", account.getId())
                .claim("version", account.getSessionVersion());
        assertThatThrownBy(() -> converter.convert(token.claim("runtime", "development").build()))
                .hasMessageContaining("another environment");
        assertThatThrownBy(() -> converter.convert(token.claim("runtime", "staging").build()))
                .hasMessageContaining("inactive");
    }

    private String otp(String secret, int offset) throws Exception {
        return new DefaultCodeGenerator().generate(secret, START.getEpochSecond() / 30 + offset);
    }

    private UserAccount invite() {
        return access.invite(EMAIL, "Test account", UserRole.ADMIN, null, null);
    }

    @Test
    void noActiveAccountUntilTwoFactorsAndNoTicketOrOtpReplay() throws Exception {
        var account = invite();
        assertThat(account.isEnabled()).isFalse();
        String code = mail.code;
        var setup = access.prepare(code);
        assertThatThrownBy(() -> access.prepare(code)).isInstanceOf(ResponseStatusException.class);
        String pin = otp(setup.secret(), 0);
        var result = access.finish(setup.exchange(), PASS, pin);
        assertThat(result.recoveryCodes()).hasSize(5).doesNotHaveDuplicates();
        assertThat(account.getAuthenticator()).doesNotContain(setup.secret());
        assertThat(account.getVerifiedMs()).isNotNull();
        assertThatThrownBy(() -> access.finish(setup.exchange(), PASS, pin)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> auth.login(EMAIL, PASS, pin)).isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> auth.login(EMAIL, PASS, null)).isInstanceOf(BadCredentialsException.class);
        assertThat(auth.login(EMAIL, PASS, otp(setup.secret(), 1)).accessToken()).isNotBlank();
        assertThat(audit.recent(null, Long.MAX_VALUE).toString()).doesNotContain(EMAIL, PASS, code, setup.secret());
    }

    @Test
    void resetRetainsAuthenticatorAndInvalidatesOlderSessions() throws Exception {
        var account = invite();
        var setup = access.prepare(mail.code);
        access.finish(setup.exchange(), PASS, otp(setup.secret(), -1));
        String original = account.getAuthenticator();
        long version = account.getSessionVersion();
        access.requestReset(EMAIL);
        var reset = access.prepare(mail.code);
        assertThat(reset.secret()).isNull();
        var result = access.finish(reset.exchange(), PASS + "new", otp(setup.secret(), 0));
        assertThat(result.recoveryCodes()).isEmpty();
        assertThat(account.getAuthenticator()).isEqualTo(original);
        assertThat(account.getSessionVersion()).isGreaterThan(version);
        assertThatThrownBy(() -> auth.login(EMAIL, PASS, null)).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void expiredCodeAndSupersededCodeAreRejected() {
        var account = invite();
        String old = mail.code;
        access.requestReset(EMAIL);
        db.update("update access_tickets set expires_ms=0 where account_id=?", account.getId());
        assertThatThrownBy(() -> access.prepare(old)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> access.prepare(mail.code)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void lostDeviceRequiresBackupAndFreshMailboxVerification() throws Exception {
        var account = invite();
        var setup = access.prepare(mail.code);
        var result = access.finish(setup.exchange(), PASS, otp(setup.secret(), 0));
        var backup = result.recoveryCodes().getFirst();
        access.replaceDevice(EMAIL, PASS, backup);
        assertThat(account.isEnabled()).isFalse();
        var replacement = access.prepare(mail.code);
        assertThat(replacement.secret()).isNotEqualTo(setup.secret());
        access.finish(replacement.exchange(), PASS, otp(replacement.secret(), 0));
        assertThatThrownBy(() -> access.replaceDevice(EMAIL, PASS, backup)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void wrongAccountCannotOpenAuthenticator() {
        String cipher = keys.seal("one", keys.newAuthenticator());
        assertThatThrownBy(() -> keys.open("two", cipher)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void attemptBudgetPersistsAcrossRequestsAndIgnoresCase() {
        String random = UUID.randomUUID().toString();
        limiter.check("test", random, "local", 1);
        assertThatThrownBy(() -> limiter.check("test", random.toUpperCase(), "local", 1))
                .isInstanceOfSatisfying(ResponseStatusException.class, ex -> assertThat(ex.getStatusCode().value()).isEqualTo(429));
    }

    @Test
    void signedAuditDetectsEditsAndScopesResults() {
        audit.add("actor", "clinic-A", "OPENED", "ref", "OK");
        audit.add("actor", "clinic-B", "CHANGED", "ref", "OK");
        assertThat(audit.verify().valid()).isTrue();
        assertThat(audit.recent("clinic-A", Long.MAX_VALUE)).hasSize(1);
        db.update("update audit_events set outcome='ALTERED' where site_id='clinic-A'");
        assertThat(audit.verify().valid()).isFalse();
    }
}
