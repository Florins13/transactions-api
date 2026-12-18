# Multi-stage build: compiles the app inside Docker, so no local JDK/Maven is needed.

# --- Build stage ---
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# --- Runtime stage ---
FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 185 --home-dir /app spring
WORKDIR /app
COPY --from=build --chown=185 /build/target/transactions-api-*.jar /app/app.jar
# H2 database directory (mounted as a volume); owned by the runtime user
RUN mkdir -p /app/data && chown 185 /app/data
USER 185
EXPOSE 8090
ENV PORT=8090
ENV JAVA_OPTS=""
ENTRYPOINT [ "sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar" ]
