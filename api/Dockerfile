# syntax=docker/dockerfile:1

FROM mwader/static-ffmpeg:9.1 AS ffmpeg

FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline
COPY src/ src/
RUN ./mvnw -B -q package -DskipTests && cp target/pegatinas-api-*.jar /app.jar

FROM build AS test
COPY --from=ffmpeg /ffmpeg /ffprobe /usr/local/bin/
CMD ["./mvnw", "-B", "test"]

FROM eclipse-temurin:25-jre-alpine
COPY --from=ffmpeg /ffmpeg /ffprobe /usr/local/bin/
RUN addgroup -S -g 1000 app && adduser -S -u 1000 -G app app \
    && mkdir -p /data/stickers && chown app:app /data/stickers
WORKDIR /app
COPY --from=build /app.jar app.jar
USER app
ENV STORAGE_DIR=/data/stickers
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD wget -qO /dev/null http://127.0.0.1:8080/api/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-jar", "app.jar"]
