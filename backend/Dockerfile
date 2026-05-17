# ── Stage 1: Build ────────────────────────────────────────────
FROM gradle:8.11-jdk17 AS build

WORKDIR /app
COPY build.gradle.kts settings.gradle.kts gradle.properties ./
COPY gradle ./gradle
COPY src ./src

RUN gradle buildFatJar --no-daemon --parallel

# ── Stage 2: Runtime ──────────────────────────────────────────
FROM eclipse-temurin:17-jre-alpine

ARG YASNO_UID=10001
ARG YASNO_GID=10001

RUN addgroup -S -g "${YASNO_GID}" yasno && \
    adduser -S -D -H -u "${YASNO_UID}" -G yasno yasno

WORKDIR /app
COPY --from=build /app/build/libs/*-all.jar app.jar
RUN mkdir -p /app/uploads/images && chown -R yasno:yasno /app

# Non-root user
USER yasno

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --start-period=10s \
    CMD wget -qO- http://localhost:8080/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
