# Use the same pinned, patched Java 21 runtime baseline as profile-service.
FROM eclipse-temurin:21-jre-noble@sha256:0eda5830ed7b669abc246a8dc520ea8a23cab06f9a8d4b6964109e2f2394e46f

USER root
RUN apt-get update \
    && apt-get upgrade -y \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

RUN mkdir -p /app/logs \
    && chown -R 65532:65532 /app
COPY --chown=65532:65532 docker/logs /app/logs
COPY --chown=65532:65532 target/social-content-service-0.1.0-SNAPSHOT.jar app.jar
USER 65532:65532

EXPOSE 8080

ENTRYPOINT ["java","-jar","/app/app.jar"]
