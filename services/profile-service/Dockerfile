FROM eclipse-temurin:21.0.8_9-jre-jammy
WORKDIR /app
COPY target/profile-service-0.1.0-SNAPSHOT.jar app.jar
RUN mkdir -p /app/logs && chown 10001:10001 /app/logs
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
