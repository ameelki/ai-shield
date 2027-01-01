FROM maven:3.9.11 AS build
FROM eclipse-temurin:21.0.9_10-jre
COPY --from=build app.jar app.jar
USER 1000
