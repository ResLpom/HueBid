# Build HueBid with Java 21; the application targets Java 21.
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN mkdir -p /var/lib/huebid/ekyc /var/lib/huebid/products \
    && useradd --system --uid 10001 --create-home huebid \
    && chown -R huebid:huebid /app /var/lib/huebid
COPY --from=build --chown=huebid:huebid /workspace/target/huebid-backend-0.0.1-SNAPSHOT.jar /app/app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
