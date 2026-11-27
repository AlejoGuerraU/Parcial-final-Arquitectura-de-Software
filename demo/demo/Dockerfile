# Stage 1: Build the Spring Boot application
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder

WORKDIR /app

# Copy pom.xml and cache dependencies
COPY demo/demo/pom.xml ./
RUN mvn dependency:go-offline -B || true

# Copy source code and package executable jar
COPY demo/demo/src ./src
RUN mvn clean package -DskipTests -B

# Stage 2: Minimal and secure runtime image
FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# Security: run application as non-root user
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# Copy compiled JAR from builder
COPY --from=builder /app/target/*.jar app.jar

USER appuser:appgroup

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
