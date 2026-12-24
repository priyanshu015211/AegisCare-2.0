package com.aegiscare.security;

import org.springframework.core.env.Environment;
import com.aegiscare.config.DeploymentPolicy;
import com.aegiscare.entity.UserAccount;
import com.aegiscare.repository.UserAccountRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import java.util.List;

/** Resolves current account status and role on every authenticated request. */
@Component
public class AccountAwareJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {
    private final UserAccountRepository accounts;
    private final String runtime;
    private final boolean hosted;

    public AccountAwareJwtAuthenticationConverter(UserAccountRepository accounts, Environment env) {
        runtime = env.getProperty("aegiscare.runtime", "development");
        hosted = DeploymentPolicy.hosted(env);
        this.accounts = accounts;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        if (!runtime.equals(jwt.getClaimAsString("runtime"))) {
            throw new InvalidBearerTokenException("Session belongs to another environment");
        }
        String userId = jwt.getClaimAsString("userId");
        UserAccount account = accounts.findById(userId == null ? "" : userId)
                .filter(UserAccount::isEnabled)
                .filter(a -> !hosted || (a.getVerifiedMs() != null && a.getAuthenticator() != null))
                .orElseThrow(() -> new InvalidBearerTokenException("Account is inactive or no longer exists"));
        if (!(jwt.getClaim("version") instanceof Number version)
                || version.longValue() != account.getSessionVersion()
                || !account.getId().equals(jwt.getSubject())) {
            throw new InvalidBearerTokenException("Session has ended");
        }
        return new JwtAuthenticationToken(jwt,
                List.of(new SimpleGrantedAuthority("ROLE_" + account.getRole().name())),
                account.getEmail());
    }
}
