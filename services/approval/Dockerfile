FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

COPY services/common/pom.xml services/common/pom.xml
COPY services/common/src services/common/src
COPY services/approval/pom.xml services/approval/pom.xml
COPY services/approval/src services/approval/src
RUN mvn -q -f services/common/pom.xml -DskipTests install
RUN mvn -q -f services/approval/pom.xml -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd -r -u 10001 appuser
COPY --from=build /build/services/approval/target/*.jar /app/app.jar
USER appuser
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=5 \
    CMD curl -fsS http://localhost:8080/actuator/health/readiness || exit 1
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
