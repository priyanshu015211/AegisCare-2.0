package com.aegiscare;

import com.aegiscare.config.StorageDataSourceInitializer;
import com.aegiscare.service.StaffAccess;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import java.util.ArrayList;
import java.util.Arrays;

@SpringBootApplication
public class AegisCareApplication {
    public static void main(String[] args) {
        var app = new SpringApplicationBuilder(AegisCareApplication.class)
                .initializers(new StorageDataSourceInitializer());
        var options = new ArrayList<>(Arrays.asList(args));
        if (!options.remove("--provision-first-admin")) {
            app.run(args);
            return;
        }
        if (!options.isEmpty()) throw new IllegalArgumentException("Provisioning must run alone");
        // Initialize Flyway and the same services without opening a web listener.
        try (var context = app.run("--server.port=-1")) {
            var email = context.getEnvironment().getRequiredProperty("AEGISCARE_FIRST_ADMIN_EMAIL");
            context.getBean(StaffAccess.class).provisionFirst(email);
            System.out.println("Initial operator invited. Complete mailbox verification and authenticator setup.");
        }
    }
}
