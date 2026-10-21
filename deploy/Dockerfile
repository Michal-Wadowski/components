# Runtime image only: the jar is built on redmi-node (./mvnw package) and copied in by deploy-minipc.sh,
# so minipc never compiles. Java 25 matches the project's release level.
FROM eclipse-temurin:25-jre

WORKDIR /app
COPY components.jar /app/components.jar

EXPOSE 8080
# A small catalog: searches load at most a few hundred parts, so a small heap is plenty
ENTRYPOINT ["java", "-Xmx192m", "-XX:+UseSerialGC", "-jar", "/app/components.jar"]
