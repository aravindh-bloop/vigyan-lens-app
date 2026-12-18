# Build from the repo root:  docker build -f server/Dockerfile -t vigyan-server .
# Run:                       docker run --env-file server/.env -p 8080:8080 vigyan-server
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
COPY build-logic build-logic
COPY core/common core/common
COPY server server
# Gradle configures every module listed in settings; keep only what the server needs.
RUN sed -i -E '/include\(":(server|core:common)"\)/!s/^include\(/\/\/ include(/' settings.gradle.kts \
 && ./gradlew --no-daemon -q :server:installDist

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/server/build/install/server /app/server
COPY content/schemas /app/content/schemas
ENV SCHEMA_DIR=/app/content/schemas DATA_DIR=/app/data PACKS_DIR=/app/packs PORT=8080
EXPOSE 8080
CMD ["/app/server/bin/server"]
