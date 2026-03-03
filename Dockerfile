# Multi-stage Dockerfile for GPS-Based Toll System
# Stage 1: Build stage
FROM maven:3.9.6-eclipse-temurin-17 AS builder

# Set working directory
WORKDIR /app

# Copy Maven configuration files
COPY pom.xml .
COPY .mvn .mvn
COPY mvnw .
COPY mvnw.cmd .

# Download dependencies (this layer will be cached if pom.xml doesn't change)
RUN mvn dependency:go-offline -B

# Copy source code
COPY src ./src

# Build the application
RUN mvn clean package -DskipTests -B

# Stage 2: Runtime stage
FROM eclipse-temurin:17-jre-alpine

# Install required packages
RUN apk add --no-cache \
    curl \
    tzdata \
    && rm -rf /var/cache/apk/*

# Set timezone
ENV TZ=Asia/Kolkata
RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

# Create application user
RUN addgroup -g 1001 -S tollapp && \
    adduser -u 1001 -S tollapp -G tollapp

# Set working directory
WORKDIR /app

# Copy the built JAR from builder stage
COPY --from=builder /app/target/tollTool-*.jar app.jar

# Copy configuration files
COPY --from=builder /app/src/main/resources/application*.properties ./config/

# Create directories for logs and data
RUN mkdir -p /app/logs /app/data && \
    chown -R tollapp:tollapp /app

# Switch to non-root user
USER tollapp

# Expose application port
EXPOSE 8080

# Health check
HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD curl -f http://localhost:8080/actuator/health || exit 1

# JVM options for containerized environment
ENV JAVA_OPTS="-XX:+UseContainerSupport \
               -XX:MaxRAMPercentage=75.0 \
               -XX:+UseG1GC \
               -XX:+UseStringDeduplication \
               -XX:+OptimizeStringConcat \
               -Djava.security.egd=file:/dev/./urandom \
               -Dspring.profiles.active=docker"

# Application configuration
ENV SERVER_PORT=8080
ENV MANAGEMENT_SERVER_PORT=8081

# Database configuration (will be overridden by environment variables)
ENV SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/toll_system
ENV SPRING_DATASOURCE_USERNAME=toll_user
ENV SPRING_DATASOURCE_PASSWORD=toll_password

# Redis configuration
ENV SPRING_DATA_REDIS_HOST=redis
ENV SPRING_DATA_REDIS_PORT=6379

# RabbitMQ configuration
ENV SPRING_RABBITMQ_HOST=rabbitmq
ENV SPRING_RABBITMQ_PORT=5672
ENV SPRING_RABBITMQ_USERNAME=guest
ENV SPRING_RABBITMQ_PASSWORD=guest

# Logging configuration
ENV LOGGING_FILE_PATH=/app/logs
ENV LOGGING_LEVEL_COM_EXAMPLE_TOLLTOOL=INFO

# Run the application
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]

# Labels for metadata
LABEL maintainer="Toll System Team"
LABEL version="1.0.0"
LABEL description="GPS-Based Dynamic Toll Collection System"
LABEL org.opencontainers.image.source="https://github.com/example/toll-system"
LABEL org.opencontainers.image.documentation="https://github.com/example/toll-system/README.md"