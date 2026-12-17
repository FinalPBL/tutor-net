# Align with repository security baseline (identity-service / social-content-service):
# pinned Temurin 21 Noble JRE with Ubuntu package security updates, non-root user 65532,
# and /tmp logging so K3s readOnlyRootFilesystem=true pods can write rotating logs.
FROM eclipse-temurin:21-jre-noble@sha256:0eda5830ed7b669abc246a8dc520ea8a23cab06f9a8d4b6964109e2f2394e46f

USER root
RUN apt-get update \
    && apt-get upgrade -y \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
RUN mkdir -p /app/logs \
    && chown -R 65532:65532 /app
COPY --chown=65532:65532 target/social-graph-service-0.1.0-SNAPSHOT.jar app.jar

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError" \
    LOG_FILE=/tmp/social-graph/application.log \
    LOG_FILE_PATTERN=/tmp/social-graph/application-%d{yyyy-MM-dd}.%i.log.gz

USER 65532:65532
EXPOSE 8080
STOPSIGNAL SIGTERM
ENTRYPOINT ["java", "-Djava.awt.headless=true", "-jar", "/app/app.jar"]
