FROM gcr.io/distroless/java21-debian13:nonroot

WORKDIR /app

COPY --chown=65532:65532 docker/logs /app/logs
COPY target/profile-service-0.1.0-SNAPSHOT.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java","-jar","/app/app.jar"]
