# Package the JAR produced by the preceding clean verify gate.
FROM gcr.io/distroless/java21-debian13:nonroot@sha256:249e69f52732caa6fe4d316fbad209a624ca9652f9c3f61a0dfc91105bdee0e3

WORKDIR /app
COPY --chown=65532:65532 target/search-service-*.jar /app/app.jar

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError" \
    LOG_FILE=/tmp/search/application.log \
    LOG_FILE_PATTERN=/tmp/search/application-%d{yyyy-MM-dd}.%i.log.gz

USER 65532:65532
EXPOSE 8080
STOPSIGNAL SIGTERM
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
