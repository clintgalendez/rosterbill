# syntax=docker/dockerfile:1

# Both services are built once here, then copied into their own image below.
FROM eclipse-temurin:25-jdk@sha256:a3004be8af9de358fb952d3535a3c3475d16d32430b9dff29f91a6fb8f9c8677 AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon :timesheet-service:bootJar :billing-service:bootJar
# Splitting the jar lets a code change reuse the image layer that holds the libraries.
RUN for service in timesheet billing; do \
      cp $service-service/build/libs/$service-service.jar application.jar && \
      java -Djarmode=tools -jar application.jar extract --layers --destination /out/$service; \
    done

FROM eclipse-temurin:25-jre@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a AS runtime
WORKDIR /app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
COPY deploy/healthcheck.sh /healthcheck.sh
USER 10001:10001
ENTRYPOINT ["java", "-jar", "application.jar"]

FROM runtime AS timesheet-service
EXPOSE 8081
COPY --from=build /out/timesheet/dependencies/ ./
COPY --from=build /out/timesheet/spring-boot-loader/ ./
COPY --from=build /out/timesheet/snapshot-dependencies/ ./
COPY --from=build /out/timesheet/application/ ./

FROM runtime AS billing-service
EXPOSE 8082
COPY --from=build /out/billing/dependencies/ ./
COPY --from=build /out/billing/spring-boot-loader/ ./
COPY --from=build /out/billing/snapshot-dependencies/ ./
COPY --from=build /out/billing/application/ ./
