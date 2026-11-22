# LPRanking 실행 이미지 (T2-5)
#
# jar는 내 PC에서 미리 빌드해서(.\gradlew clean bootJar → build/libs/lpranking.jar) 서버로 복사한다.
# 메모리 1GB짜리 작은 EC2에서 Gradle 빌드를 하면 느리고 메모리가 모자랄 수 있기 때문이다.
# 서버에서는 이 파일과 lpranking.jar를 같은 폴더에 두고 `docker build -t lpranking:1 .` (deploy/DEPLOY.md 참고)
# 내 PC에서 직접 만들어 볼 때는 `docker build --build-arg JAR_FILE=build/libs/lpranking.jar -t lpranking:1 .`
FROM eclipse-temurin:25-jre

# 컨테이너의 로그 시각을 한국 시간으로. 앱 자체의 시간대는 main()에서 Asia/Seoul로 고정한다
ENV TZ=Asia/Seoul

# root가 아닌 전용 사용자로 실행한다 (앱이 뚫려도 컨테이너 안의 권한을 최소로)
RUN groupadd --system app && useradd --system --gid app --no-create-home app

WORKDIR /app
ARG JAR_FILE=lpranking.jar
COPY --chown=app:app ${JAR_FILE} app.jar
USER app

EXPOSE 8080

# MaxRAMPercentage=70: 서버(컨테이너) 메모리의 70%까지만 힙으로 쓴다.
# 1GB 서버에서 메모리가 모자라면 운영체제가 앱을 강제로 종료할 수 있어서 상한을 둔다.
# 더 바꾸고 싶으면 docker run -e JAVA_TOOL_OPTIONS="..."로 덮어쓸 수 있다 (JVM이 자동으로 읽는 환경 변수)
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-jar", "/app/app.jar"]
