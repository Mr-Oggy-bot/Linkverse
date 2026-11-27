# One production web service: React assets are bundled into the Java 21 JAR.
FROM node:22-alpine AS frontend
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /build/backend
COPY backend/pom.xml ./pom.xml
COPY backend/src ./src
COPY --from=frontend /build/frontend/dist ./src/main/resources/static
RUN --mount=type=cache,target=/root/.m2 mvn -B -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-alpine
RUN apk add --no-cache curl && addgroup -S linkverse && adduser -S -G linkverse linkverse
WORKDIR /app
COPY --from=backend --chown=linkverse:linkverse /build/backend/target/linkverse-1.0.0.jar ./linkverse.jar
COPY --chown=linkverse:linkverse deploy/entrypoint.sh ./entrypoint.sh
RUN chmod 755 ./entrypoint.sh
USER linkverse
ENV PORT=8080 SPRING_PROFILES_ACTIVE=cloud FRONTEND_ENABLED=true
ENV JAVA_TOOL_OPTIONS="-Xms64m -Xmx256m -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=32m -Xss512k -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=8s --start-period=120s --retries=3 CMD curl --fail --silent "http://127.0.0.1:${PORT}/api/health" || exit 1
ENTRYPOINT ["/app/entrypoint.sh"]
