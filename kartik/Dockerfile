# Build stage
FROM maven:3.8.5-openjdk-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn clean package -DskipTests

# Run stage
FROM openjdk:17.0.1-jdk-slim
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
RUN java -Djarmode=tools -jar app.jar extract --destination extracted && rm app.jar
EXPOSE 8080
ENTRYPOINT ["java","-XX:TieredStopAtLevel=1","-Xms128m","-Xmx384m","-XX:+UseSerialGC","-XX:MaxMetaspaceSize=128m","-jar","extracted/app.jar"]