package com.aegiscare.config;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Check the resolved settings before a database connection or migration can start. */
public final class DeploymentPolicy {
    private static final Set<String> MODES = Set.of("development", "staging", "production");
    private DeploymentPolicy() {}

    public static boolean hosted(Environment env) {
        return env.acceptsProfiles(Profiles.of("staging", "production"));
    }

    static String validate(Environment env) {
        String[] profiles = env.getActiveProfiles();
        if (profiles.length == 0) profiles = env.getDefaultProfiles();
        require(profiles.length == 1 && MODES.contains(profiles[0]),
                "Choose exactly one profile (development, staging or production).");
        String mode = profiles[0];
        if ("development".equals(mode)) return mode;

        require(enabled(env, "aegiscare.storage.require-mysql"), "Hosted profiles require MySQL.");
        require(!enabled(env, "aegiscare.demo-data.enabled"), "Demo data is limited to development.");
        require(value(env, "aegiscare.voice.google-api-key").isEmpty(), "Remove the external speech key.");
        require(!"production".equals(mode) || !enabled(env, "aegiscare.security.bootstrap-admin.enabled"),
                "Production bootstrap is disabled. Provision accounts separately.");
        String key = value(env, "aegiscare.security.jwt.secret");
        require(key.getBytes(StandardCharsets.UTF_8).length >= 32 && !key.startsWith("REPLACE_"),
                "Supply a unique signing key of at least 32 bytes.");
        for (String field : new String[]{"HOST", "USER", "PASSWORD", "FROM"}) {
            require(!value(env, "AEGISCARE_SMTP_" + field).isBlank(), "Configure the staff mail service.");
        }
        String mfa = value(env, "AEGISCARE_MFA_KEY");
        String audit = value(env, "AEGISCARE_AUDIT_KEY");
        require(validKey(mfa) && validKey(audit) && !mfa.equals(audit) && !mfa.equals(key) && !audit.equals(key),
                "Set independent Base64 keys (32 random bytes each) for MFA and audit.");
        for (String origin : value(env, "aegiscare.cors.allowed-origins").split(",", -1)) {
            require(isOrigin(origin.trim()), "Set explicit HTTPS frontend origins without a path or wildcard.");
        }
        require(value(env, "spring.datasource.url").isEmpty() && value(env, "spring.flyway.url").isEmpty()
                && value(env, "spring.datasource.hikari.jdbc-url").isEmpty(),
                "Use only AEGISCARE_MYSQL_* to select hosted storage.");
        String url = value(env, "AEGISCARE_MYSQL_JDBC_URL");
        require(url.startsWith("jdbc:mysql://") && !value(env, "AEGISCARE_MYSQL_USERNAME").isEmpty()
                && !value(env, "AEGISCARE_MYSQL_PASSWORD").isEmpty(), "Supply the three MySQL settings.");
        return mode;
    }

    private static boolean validKey(String key) {
        try {
            byte[] bytes = java.util.Base64.getDecoder().decode(key);
            return bytes.length == 32 && java.util.Base64.getEncoder().encodeToString(bytes).equals(key);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean enabled(Environment env, String name) {
        return env.getProperty(name, Boolean.class, false);
    }

    private static String value(Environment env, String name) {
        return env.getProperty(name, "").trim();
    }

    private static boolean isOrigin(String input) {
        try {
            URI uri = URI.create(input);
            return "https".equals(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
                    && uri.getRawQuery() == null && uri.getRawFragment() == null && uri.getRawPath().isEmpty()
                    && uri.getPort() != 0 && uri.getPort() <= 65535 && !input.endsWith(":");
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalStateException(message);
    }
}
