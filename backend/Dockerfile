# 백엔드 운영 이미지. 빌드는 JDK, 실행은 JRE 이미지에서 한다.
# 베이스 이미지는 태그와 digest로 고정한다 (AGENTS.md 의존성 규칙: 공개 7일 지난 버전)

FROM eclipse-temurin:21.0.13_9-jdk-alpine@sha256:82801f9dcdcbad5a05082aba8c86d1da5b72ccb498e71318b1f91b5a477887b3 AS build
# Java4Shell(CVE-2026-114938) 완화: Temurin 수정판(21.0.13.1)이 아직 없어서 JDK Base64 디코더의 AVX-512 경로를 끈다
ENV JAVA_TOOL_OPTIONS="-XX:-UseBASE64Intrinsics"
WORKDIR /app
# 의존성만 먼저 받아 두면 소스만 바뀐 빌드에서 이 층을 재사용한다
COPY gradlew settings.gradle build.gradle gradle.lockfile ./
COPY gradle gradle
RUN ./gradlew --no-daemon -q dependencies > /dev/null
COPY src src
# 테스트는 CI에서 돌린다. 툴체인 자동 감지를 꺼서 이 이미지의 JDK만 쓴다
RUN ./gradlew --no-daemon -Dorg.gradle.java.installations.auto-detect=false bootJar -x test \
    && cp "$(ls build/libs/*.jar | grep -v -- '-plain.jar$')" /app/app.jar

# 파이썬은 따로 받아 둔다. install-python.sh가 바뀌지 않으면 이 층을 재사용한다
FROM eclipse-temurin:21.0.13_9-jre-alpine@sha256:ac05c3c42b7c2f1a52c9bd52f01041fa1958231b15ebeae7420429cbc5baf474 AS python
COPY install-python.sh /tmp/install-python.sh
RUN sh /tmp/install-python.sh

FROM eclipse-temurin:21.0.13_9-jre-alpine@sha256:ac05c3c42b7c2f1a52c9bd52f01041fa1958231b15ebeae7420429cbc5baf474
ENV JAVA_TOOL_OPTIONS="-XX:-UseBASE64Intrinsics"
# 순위 링크 썸네일·피드 파이프라인(.py) 실행용 파이썬. 파이프라인은 표준 라이브러리만 쓴다(pip 패키지 없음).
# 파이프라인 파일은 저장소와 이미지에 넣지 않고, 서버 폴더(/home/trendizm/python)를 /data/python으로 연결한다(compose.prod.yaml).
# Alpine 저장소(apk)가 아니라 정확한 버전·체크섬의 릴리스 파일로 설치한다(이유와 버전 올리는 법은 install-python.sh, #317)
COPY --from=python /opt/python /opt/python
RUN ln -s /opt/python/bin/python3 /usr/local/bin/python3 && python3 --version
# uid는 100으로 고정한다. 서버 업로드 폴더(/home/trendizm/images, files)의 쓰기 권한(ACL)이 이 번호를 기준으로 한다(docs/deploy.md '업로드 폴더').
RUN addgroup -S app && adduser -S -G app -H -u 100 app
WORKDIR /app
COPY --from=build /app/app.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
