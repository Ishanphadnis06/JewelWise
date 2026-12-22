# Stage 1: Build Spring Boot executable JAR with Maven & Java 21
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B package -DskipTests && mv target/jewelwise-backend-*.jar target/app.jar

# Stage 2: Minimal Java 21 runtime image (non-root user + persistent upload dir)
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S jewelwise && adduser -S jewelwise -G jewelwise \
    && mkdir -p /var/jewelwise/uploads \
    && chown -R jewelwise:jewelwise /app /var/jewelwise/uploads

COPY --from=builder --chown=jewelwise:jewelwise /build/target/app.jar /app/app.jar

ENV SERVER_PORT=8080 \
    SERVER_FORWARD_HEADERS_STRATEGY=framework \
    JEWELWISE_UPLOAD_DIR=/var/jewelwise/uploads \
    JEWELWISE_STORAGE_MODE=filesystem \
    FLYWAY_ENABLED=true \
    SPRING_DATASOURCE_DRIVER_CLASS_NAME=com.mysql.cj.jdbc.Driver \
    SPRING_JPA_HIBERNATE_DDL_AUTO=none \
    SPRING_JPA_SHOW_SQL=false \
    SPRING_SQL_INIT_MODE=never \
    SPRING_FLYWAY_ENABLED=true \
    SPRING_FLYWAY_LOCATIONS=classpath:db/migration \
    SPRING_FLYWAY_VALIDATE_ON_MIGRATE=true \
    SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE=6MB \
    SPRING_SERVLET_MULTIPART_MAX_REQUEST_SIZE=6MB

VOLUME ["/var/jewelwise/uploads"]
EXPOSE 8080

USER jewelwise

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
  CMD wget -qO- "http://127.0.0.1:${SERVER_PORT:-8080}/api/health" >/dev/null || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-Djava.security.egd=file:/dev/./urandom", "-jar", "/app/app.jar"]
