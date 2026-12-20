FROM node:22-bookworm-slim AS ui
WORKDIR /ui
COPY frontend/package*.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY backend/pom.xml .
COPY backend/src/main/ src/main/
COPY --from=ui /ui/dist/ src/main/resources/static/
RUN mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar /app/cartpool.jar
USER 10001:10001
ENV SPRING_PROFILES_ACTIVE=prod
# Render supplies a PostgreSQL URI. Pass credentials separately to avoid logging them in the JDBC URL.
CMD ["sh", "-ec", "if [ -n \"${DATABASE_URL:-}\" ]; then export SPRING_DATASOURCE_URL=jdbc:postgresql://${DATABASE_URL##*@}; unset DATABASE_URL; fi; exec java -XX:MaxRAMPercentage=55 -XX:ActiveProcessorCount=2 -jar /app/cartpool.jar"]
