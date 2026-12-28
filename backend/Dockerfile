# syntax=docker/dockerfile:1
FROM eclipse-temurin:17-jdk-jammy AS build
WORKDIR /build
# 国内 Maven 镜像（服务器在阿里云，直连 Maven Central 很慢）
RUN mkdir -p /root/.m2 \
    && printf '%s\n' \
       '<?xml version="1.0" encoding="UTF-8"?>' \
       '<settings><mirrors><mirror><id>aliyun</id><mirrorOf>central</mirrorOf>' \
       '<url>https://maven.aliyun.com/repository/public</url></mirror></mirrors></settings>' \
       > /root/.m2/settings.xml
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
# 依赖层独立缓存：源码变化不会重新下载依赖
RUN --mount=type=cache,target=/root/.m2/repository ./mvnw -B -q -DskipTests dependency:go-offline
COPY src src
RUN --mount=type=cache,target=/root/.m2/repository ./mvnw -B -q -DskipTests package \
    && cp target/*.jar /build/app.jar

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN sed -i 's@//archive.ubuntu.com@//mirrors.aliyun.com@g; s@//security.ubuntu.com@//mirrors.aliyun.com@g' /etc/apt/sources.list \
    && apt-get update \
    && apt-get install -y --no-install-recommends curl fonts-droid-fallback \
    && rm -rf /var/lib/apt/lists/* \
    && useradd -r -u 10001 appuser
COPY --from=build /build/app.jar /app/app.jar
RUN mkdir -p /app/data/files /app/logs && chown -R appuser:appuser /app
USER appuser
ENV JAVA_OPTS="-Xms256m -Xmx512m"
ENV LOG_PATH=/app/logs
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=5 \
    CMD curl -fsS http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
