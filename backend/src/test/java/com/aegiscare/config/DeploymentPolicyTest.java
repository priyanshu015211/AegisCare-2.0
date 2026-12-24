package com.aegiscare.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeploymentPolicyTest {
    private MockEnvironment staging() {
        var env = new MockEnvironment()
                .withProperty("AEGISCARE_SMTP_HOST", "mail.example.test")
                .withProperty("AEGISCARE_SMTP_USER", "synthetic")
                .withProperty("AEGISCARE_SMTP_PASSWORD", "synthetic")
                .withProperty("AEGISCARE_SMTP_FROM", "staff@example.test")
                .withProperty("AEGISCARE_MFA_KEY", java.util.Base64.getEncoder().encodeToString("m".repeat(32).getBytes()))
                .withProperty("AEGISCARE_AUDIT_KEY", java.util.Base64.getEncoder().encodeToString("a".repeat(32).getBytes()))
                .withProperty("aegiscare.storage.require-mysql", "true")
                .withProperty("aegiscare.security.jwt.secret", "x".repeat(48))
                .withProperty("aegiscare.cors.allowed-origins", "https://staff.example.test")
                .withProperty("AEGISCARE_MYSQL_JDBC_URL", "jdbc:mysql://test/site?sslMode=REQUIRED")
                .withProperty("AEGISCARE_MYSQL_USERNAME", "test")
                .withProperty("AEGISCARE_MYSQL_PASSWORD", "dummy");
        env.setActiveProfiles("staging");
        return env;
    }

    @Test
    void developmentDoesNotRequireAHostedDatabase() {
        var env = new MockEnvironment();
        env.setDefaultProfiles("development");
        assertThat(DeploymentPolicy.validate(env)).isEqualTo("development");
        assertThat(DeploymentPolicy.hosted(env)).isFalse();
    }

    @Test
    void rejectsUnknownAndMixedProfiles() {
        var env = staging();
        env.setActiveProfiles("stagin");
        reject(env);
        env.setActiveProfiles("development", "production");
        reject(env);
    }

    @Test
    void rejectsPasswordBootstrapOnBothHostedProfiles() {
        var env = staging().withProperty("aegiscare.security.bootstrap-admin.enabled", "true");
        reject(env);
        assertThat(DeploymentPolicy.validate(staging())).isEqualTo("staging");
        env.setActiveProfiles("production");
        reject(env);
        env.setProperty("aegiscare.security.bootstrap-admin.enabled", "false");
        assertThat(DeploymentPolicy.validate(env)).isEqualTo("production");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "*", "http://test", "https://*.test", "https://staff.test/path",
            "https://user@clinic.test", "https://site.test,", "https://first.test,http://second.test"})
    void rejectsUnsafeOrigins(String input) {
        reject(staging().withProperty("aegiscare.cors.allowed-origins", input));
    }

    @Test
    void failsBeforeDatabaseAccessAndOmitsValuesFromErrors() {
        reject(staging().withProperty("AEGISCARE_MFA_KEY", ""));
        reject(staging().withProperty("AEGISCARE_AUDIT_KEY", staging().getProperty("AEGISCARE_MFA_KEY")));
        reject(staging().withProperty("aegiscare.demo-data.enabled", "true"));
        reject(staging().withProperty("aegiscare.voice.google-api-key", "sensitive"));
        reject(staging().withProperty("aegiscare.security.jwt.secret", "sensitive"));
        reject(staging().withProperty("spring.datasource.url", "jdbc:h2:mem:sensitive"));
        reject(staging().withProperty("spring.flyway.url", "jdbc:mysql://other/sensitive"));
        reject(staging().withProperty("aegiscare.storage.require-mysql", "false"));
        reject(staging().withProperty("AEGISCARE_MYSQL_PASSWORD", "  "));
        reject(staging().withProperty("AEGISCARE_MYSQL_JDBC_URL", "jdbc:h2:mem:fake"));
    }

    private void reject(MockEnvironment env) {
        assertThatThrownBy(() -> DeploymentPolicy.validate(env)).isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("sensitive");
    }
}
