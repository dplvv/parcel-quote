# syntax=docker/dockerfile:1
FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp clean verify

FROM eclipse-temurin:17-jre AS runtime
LABEL org.opencontainers.image.source="https://github.com/dplvv/parcel-quote"
WORKDIR /app
COPY --from=build /src/target/parcel-quote.jar ./parcel-quote.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/parcel-quote.jar"]
CMD ["serve"]
