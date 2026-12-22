FROM node:24.23.0-bookworm-slim@sha256:f3690d9da7fcdea20facb2f14f08cbd0f6e442164d8b4bae44f11e850597b48f AS ui
WORKDIR /ui
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ .
RUN npm test && npm run build

FROM eclipse-temurin:21-jdk-jammy@sha256:22f88be5b263ffcbe2e2d70eeea13478a6010736146194f0bfb7f68d91d5bbf1 AS build
WORKDIR /app
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -ntp dependency:go-offline
COPY backend/src src
COPY --from=ui /ui/dist src/main/resources/static
RUN ./mvnw -B -ntp verify

FROM eclipse-temurin:21-jre-jammy@sha256:c49679030e6d840bd2ec87f6f0fe4bef44f788db4b80128c2b09f71563aa1a7f
WORKDIR /app
COPY --from=build /app/target/resolveai-*.jar /app/service.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-XX:MaxRAMPercentage=52","-XX:+UseSerialGC","-jar","/app/service.jar"]
