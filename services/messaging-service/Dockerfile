# Temurin 21.0.12.1+1 on Alpine 3.24; pin the official multi-platform manifest.
FROM eclipse-temurin:21-jre-alpine-3.24@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70

# Apply current Alpine 3.24 package fixes before adding the non-root application user.
RUN apk upgrade --no-cache \
    && addgroup -S -g 65532 appgroup && adduser -S -D -H -u 65532 -G appgroup appuser \
    && mkdir -p /app/logs && chown 65532:65532 /app/logs && chmod 0750 /app/logs
WORKDIR /app
COPY --chown=65532:65532 target/messaging-service-0.1.0-SNAPSHOT.jar app.jar
USER 65532:65532
EXPOSE 8080
ENTRYPOINT ["java","-Djava.awt.headless=true","-jar","/app/app.jar"]
