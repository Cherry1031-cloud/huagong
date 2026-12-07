FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# Build context is the repository root because the tenant migration scripts
# still live in the monolith until services own their tables.
COPY services/identity/pom.xml services/identity/pom.xml
RUN mvn -q -f services/identity/pom.xml -DskipTests dependency:go-offline
# Copy migrations after the dependency layer so adding a migration does not
# re-download the whole Maven dependency tree.
COPY backend/src/main/resources/db/migration backend/src/main/resources/db/migration
COPY services/identity/src services/identity/src
RUN mvn -q -f services/identity/pom.xml -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd -r -u 10001 appuser
COPY --from=build /build/services/identity/target/*.jar /app/app.jar
USER appuser
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=5 \
    CMD curl -fsS http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
