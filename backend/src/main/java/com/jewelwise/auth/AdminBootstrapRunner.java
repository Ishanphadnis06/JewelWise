package com.jewelwise.auth;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.DependsOn;
import org.springframework.stereotype.Component;

/**
 * Optionally provisions the initial administrator account from environment variables
 * (JEWELWISE_ADMIN_EMAIL & JEWELWISE_ADMIN_PASSWORD) after SchemaInitializer runs.
 * Never embeds any hardcoded credentials in source code or SQL.
 */
@Component
@DependsOn("schemaInitializer")
public class AdminBootstrapRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AuthService authService;
    private final String bootstrapEmail;
    private final String bootstrapPassword;

    public AdminBootstrapRunner(
            AuthService authService,
            @Value("${app.admin.bootstrap-email:${JEWELWISE_ADMIN_EMAIL:}}") String bootstrapEmail,
            @Value("${app.admin.bootstrap-password:${JEWELWISE_ADMIN_PASSWORD:}}") String bootstrapPassword
    ) {
        this.authService = authService;
        this.bootstrapEmail = bootstrapEmail;
        this.bootstrapPassword = bootstrapPassword;
    }

    @PostConstruct
    public void initAdminFromEnvironment() {
        if (bootstrapEmail != null && !bootstrapEmail.isBlank()
                && bootstrapPassword != null && !bootstrapPassword.isBlank()) {
            try {
                authService.ensureAdminFromEnvironment(bootstrapEmail, bootstrapPassword);
                log.info("JewelWise administrator account verified from environment configuration.");
            } catch (IllegalArgumentException ex) {
                log.warn("Skipped environment admin bootstrap: {}", ex.getMessage());
            }
        }
    }
}
