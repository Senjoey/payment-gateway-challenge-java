# Runtime image only: the jar is built by Gradle first (./gradlew bootJar), locally or in CI.
# Keeps the image small and avoids downloading Gradle inside Docker.
FROM eclipse-temurin:17-jre

RUN useradd --system --no-create-home app
USER app
WORKDIR /app

COPY build/libs/payment-gateway.jar app.jar

EXPOSE 8090
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
