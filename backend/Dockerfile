# Stage 1: Build the Spring Boot application using Maven and JDK 21
FROM maven:3.9.6-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
# Cache maven dependencies
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn clean package -DskipTests

# Stage 2: Runtime image using lightweight JDK 21
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/target/typeahead-0.0.1-SNAPSHOT.jar app.jar

# Expose the backend API port
EXPOSE 8080

# Run the jar with active optimization settings
ENTRYPOINT ["java", "-XX:+UseG1GC", "-jar", "app.jar"]
