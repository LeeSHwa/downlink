# 수신기 이미지. 시연용 sim 전용이다. Docker Desktop 은 USB COM 포트를 컨테이너에 넘기지 못한다.
FROM eclipse-temurin:21.0.11_10-jdk-noble AS build
WORKDIR /src

# 의존성 층을 소스와 분리해 소스만 바뀌면 캐시를 재사용한다
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew --no-daemon dependencies > /dev/null

COPY src src
RUN ./gradlew --no-daemon bootJar \
 && find build/libs -name '*.jar' ! -name '*-plain.jar' -exec cp {} /app.jar \;

FROM eclipse-temurin:21.0.11_10-jre-noble
COPY --from=build /app.jar /app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
