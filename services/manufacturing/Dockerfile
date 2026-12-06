FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# Build context is the repository root: the service depends on services/common.
COPY services/pom.xml services/pom.xml
COPY services/common/pom.xml services/common/pom.xml
COPY services/common/src services/common/src
COPY services/manufacturing/pom.xml services/manufacturing/pom.xml
COPY services/manufacturing/src services/manufacturing/src
RUN mvn -q -f services/pom.xml -pl manufacturing -am -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd -r -u 10001 appuser
COPY --from=build /build/services/manufacturing/target/*.jar /app/app.jar
USER appuser
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=5 \
    CMD curl -fsS http://localhost:8080/actuator/health/readiness || exit 1
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
