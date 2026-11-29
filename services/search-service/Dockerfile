# Package the JAR produced by the preceding clean verify gate.
FROM gcr.io/distroless/java21-debian13:nonroot@sha256:b22857e939bd95abd69d9d747f0421a274f9f70855ecfc335f7d97f6eeef578d

WORKDIR /app
COPY --chown=65532:65532 target/search-service-*.jar /app/app.jar

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError" \
    LOG_FILE=/tmp/search/application.log \
    LOG_FILE_PATTERN=/tmp/search/application-%d{yyyy-MM-dd}.%i.log.gz

USER 65532:65532
EXPOSE 8080
STOPSIGNAL SIGTERM
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
