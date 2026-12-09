# syntax=docker/dockerfile:1

# ---------- Étape 1 : compilation ----------
FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package \
    && java -Djarmode=tools -jar target/escale-backend.jar extract --layers --launcher --destination target/extracted

# ---------- Étape 2 : exécution ----------
FROM eclipse-temurin:21-jre-alpine AS runtime
RUN addgroup -S escale && adduser -S -G escale -H escale
WORKDIR /app
COPY --from=build --chown=escale:escale /workspace/target/extracted/dependencies/ ./
COPY --from=build --chown=escale:escale /workspace/target/extracted/spring-boot-loader/ ./
COPY --from=build --chown=escale:escale /workspace/target/extracted/snapshot-dependencies/ ./
COPY --from=build --chown=escale:escale /workspace/target/extracted/application/ ./
USER escale
ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -Duser.timezone=UTC"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD wget -qO- http://127.0.0.1:8080/actuator/health/liveness >/dev/null || exit 1
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
