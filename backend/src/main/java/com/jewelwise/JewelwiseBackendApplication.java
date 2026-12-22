package com.jewelwise;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@SpringBootApplication
public class JewelwiseBackendApplication {

	public static void main(String[] args) {
		SpringApplication app = new SpringApplication(JewelwiseBackendApplication.class);
		app.setDefaultProperties(buildEnvFallbackDefaults());
		app.run(args);
	}

	private static Map<String, Object> buildEnvFallbackDefaults() {
		Map<String, Object> defaults = new LinkedHashMap<>();
		defaults.put("spring.application.name", "jewelwise-backend");
		defaults.put("server.forward-headers-strategy", "framework");
		defaults.put("spring.jpa.hibernate.ddl-auto", "none");
		defaults.put("spring.jpa.show-sql", "false");
		defaults.put("spring.sql.init.mode", "never");
		defaults.put("spring.flyway.locations", "classpath:db/migration");
		defaults.put("spring.flyway.validate-on-migrate", "true");
		defaults.put("spring.servlet.multipart.max-file-size", "6MB");
		defaults.put("spring.servlet.multipart.max-request-size", "6MB");

		putIfEnvPresent(defaults, "SERVER_PORT", "server.port");
		putIfEnvPresent(defaults, "DB_URL", "spring.datasource.url");
		putIfEnvPresent(defaults, "DB_USERNAME", "spring.datasource.username");
		putIfEnvPresent(defaults, "DB_PASSWORD", "spring.datasource.password");
		putIfEnvPresent(defaults, "FLYWAY_ENABLED", "spring.flyway.enabled");
		putIfEnvPresent(defaults, "FLYWAY_BASELINE_ON_MIGRATE", "spring.flyway.baseline-on-migrate");
		putIfEnvPresent(defaults, "FLYWAY_BASELINE_VERSION", "spring.flyway.baseline-version");
		putIfEnvPresent(defaults, "APP_SCHEMA_INITIALIZER_ENABLED", "app.schema.initializer.enabled");
		putIfEnvPresent(defaults, "APP_SCHEMA_VERIFY_ONLY", "app.schema.initializer.verify-only");
		putIfEnvPresent(defaults, "APP_CORS_ALLOWED_ORIGINS", "app.cors.allowed-origins");

		String dbUrl = System.getenv("DB_URL");
		if (dbUrl != null && dbUrl.trim().toLowerCase(Locale.ROOT).startsWith("jdbc:mysql:")) {
			defaults.put("spring.datasource.driver-class-name", "com.mysql.cj.jdbc.Driver");
		}
		return defaults;
	}

	private static void putIfEnvPresent(Map<String, Object> target, String envKey, String propertyKey) {
		String value = System.getenv(envKey);
		if (value != null && !value.isBlank()) {
			target.put(propertyKey, value);
		}
	}

}
