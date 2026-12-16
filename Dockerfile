# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /build
COPY gradlew .
COPY gradle gradle
COPY build.gradle.kts settings.gradle.kts ./
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon > /dev/null
COPY src src
RUN ./gradlew bootJar -x test --no-daemon

FROM eclipse-temurin:21-jre-alpine
# ffmpeg: remux (-c copy) dos uploads e, no export (VideoExporter), decode/encode do video final (master 1080p, 4:5, capas).
RUN apk upgrade --no-cache && apk add --no-cache ffmpeg && addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=builder /build/build/libs/*.jar app.jar
ENV SPRING_PROFILES_ACTIVE=prod
USER app
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=40s --retries=5 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-Djava.awt.headless=true", "-XX:MaxRAMPercentage=50", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
