# Temurin 21.0.12.1+1 on Alpine 3.24.2; pin the scanned multi-platform manifest.
FROM eclipse-temurin:21-jre-alpine@sha256:51ab5e3302e7141ce665ca3ea85e8b5cd648eafbc3c0c90dd79d6537684e4555
RUN apk upgrade --no-cache brotli-libs libexpat musl musl-utils zlib

RUN addgroup -S -g 65532 appgroup && adduser -S -D -H -u 65532 -G appgroup appuser
WORKDIR /app
COPY --chown=65532:65532 target/skill-service-0.1.0-SNAPSHOT.jar app.jar
USER 65532:65532
EXPOSE 8080
ENTRYPOINT ["java","-Djava.awt.headless=true","-jar","/app/app.jar"]
