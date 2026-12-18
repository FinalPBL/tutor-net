FROM eclipse-temurin:21-jre-alpine@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70
# Keep Alpine runtime packages current while retaining the verified Temurin base digest.
RUN apk upgrade --no-cache
WORKDIR /app
COPY --chown=10001:10001 target/api-gateway-0.1.0-SNAPSHOT.jar app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-Djava.io.tmpdir=/tmp", "-jar", "/app/app.jar"]
