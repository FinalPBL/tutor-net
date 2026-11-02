# Temurin 21 runtime pinned to the repository's scanned manifest.
FROM eclipse-temurin:21-jre-alpine@sha256:82cf3d9ccbe1ed46252008d51b2f2329e6b9e8a2f4394c4bebefc3ea7f4b1372

WORKDIR /app
RUN addgroup -S -g 65532 socialcontent \
    && adduser -S -D -H -u 65532 -G socialcontent socialcontent \
    && mkdir logs \
    && chown -R 65532:65532 /app
COPY --chown=65532:65532 target/social-content-service-0.1.0-SNAPSHOT.jar app.jar
USER 65532:65532
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-Djava.awt.headless=true", "-jar", "/app/app.jar"]
