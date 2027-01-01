# syntax=docker/dockerfile:1

# Build stage: compile one module of the multi-module project with the Maven Wrapper.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY . .
ARG SERVICE
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -q -pl ${SERVICE} -am package -DskipTests

# Runtime stage: only a JRE and the executable jar, run as a non-root user.
FROM eclipse-temurin:21-jre
ARG SERVICE
WORKDIR /app
RUN useradd --system --uid 10001 app
COPY --from=build /workspace/${SERVICE}/target/${SERVICE}-*.jar app.jar
USER app
ENTRYPOINT ["java", "-jar", "app.jar"]
