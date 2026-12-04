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

FROM eclipse-temurin:21.0.13_9-jre-alpine@sha256:ac05c3c42b7c2f1a52c9bd52f01041fa1958231b15ebeae7420429cbc5baf474
ENV JAVA_TOOL_OPTIONS="-XX:-UseBASE64Intrinsics"
# 순위 링크 썸네일 파이프라인(.py) 실행용. 파이프라인은 표준 라이브러리만 쓴다(pip 패키지 없음).
# 파이프라인 파일은 저장소와 이미지에 넣지 않고, 서버 폴더(/home/trendizm/python)를 /data/python으로 연결한다(compose.prod.yaml).
# 정확한 버전으로 고정한다(Alpine 3.24, 2026-11-23 빌드). Alpine 저장소는 브랜치마다 최신 수정판만 남겨서,
# 새 수정판(-r3 등)이 나오면 이 버전을 받지 못해 빌드가 실패한다. 그때는 새 버전이 빌드된 지 7일이 지났는지 확인하고
# 이 줄과 .github/scripts/backend-test.sh의 버전을 함께 바꾼다
RUN apk add --no-cache python3=3.14.10-r2
# uid는 100으로 고정한다. 서버 업로드 폴더(/home/trendizm/images, files)의 쓰기 권한(ACL)이 이 번호를 기준으로 한다(docs/deploy.md '업로드 폴더').
RUN addgroup -S app && adduser -S -G app -H -u 100 app
WORKDIR /app
COPY --from=build /app/app.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
