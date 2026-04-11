# ---------------------------------------------------------------------------
# Dockerfile — Custom PreLab FHIR Server
# ---------------------------------------------------------------------------
# Multi-stage build:
#   Stage 1: Build the Spring Boot fat JAR with Gradle
#   Stage 2: Minimal JRE runtime image
# ---------------------------------------------------------------------------

# ---------------------------------------------------------------------------
# Stage 1: Build
# ---------------------------------------------------------------------------
FROM eclipse-temurin:21-jdk-alpine AS build

WORKDIR /build

# Copy Gradle wrapper and build files first (better layer caching)
COPY gradle/wrapper/ gradle/wrapper/
COPY gradlew gradlew
COPY build.gradle.kts settings.gradle.kts ./

# Download dependencies (cached unless build files change)
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon 2>/dev/null || true

# Copy source code
COPY src/ src/

# Build the fat JAR (skip tests — they run separately in CI)
RUN ./gradlew bootJar --no-daemon -x test

# ---------------------------------------------------------------------------
# Stage 2: Runtime
# ---------------------------------------------------------------------------
FROM eclipse-temurin:21-jre-alpine

# Create non-root user for security
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

WORKDIR /app

# Copy the fat JAR from build stage
COPY --from=build /build/build/libs/*.jar app.jar

# Switch to non-root user
USER appuser

EXPOSE 8080

# JVM tuning for container environment
ENTRYPOINT ["java", \
    "-XX:+UseContainerSupport", \
    "-XX:MaxRAMPercentage=75.0", \
    "-jar", "app.jar"]
