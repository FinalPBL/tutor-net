# Temurin 21.0.13+9 on Alpine 3.24; pin the scanned multi-platform manifest.
FROM eclipse-temurin:21-jre-alpine@sha256:82cf3d9ccbe1ed46252008d51b2f2329e6b9e8a2f4394c4bebefc3ea7f4b1372

RUN addgroup -S -g 65532 profile && adduser -S -D -H -u 65532 -G profile profile
WORKDIR /app
COPY --chown=65532:65532 target/profile-service-0.1.0-SNAPSHOT.jar app.jar
USER 65532:65532
EXPOSE 8080
ENTRYPOINT ["java","-Djava.awt.headless=true","-jar","/app/app.jar"]
