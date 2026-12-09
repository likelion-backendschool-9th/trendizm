#!/bin/sh
# 백엔드 테스트 (ci.yml, deploy.yml이 eclipse-temurin 컨테이너 안에서 실행한다. 작업 폴더는 backend)
#
# CI는 매번 빈 상태에서 플러그인·라이브러리를 내려받는다. 저장소(Maven Central, Gradle Plugin Portal)가 잠깐 응답하지 않으면
# 코드와 상관없이 "Plugin ... was not found" 같은 오류로 몇 초 만에 실패한다.
# 그래서 1단계에서 컴파일과 테스트 실행에 필요한 라이브러리를 모두 받고(resolve-test-dependencies.gradle),
# 다운로드 오류가 나면 최대 3번까지 다시 시도한다. 2단계(테스트)는 받을 것이 없으니 한 번만 돌린다.
# - 다시 시도할 때는 --refresh-dependencies를 붙인다. Gradle은 저장소가 "없음"으로 답한 결과를 ~/.gradle에 남겨서,
#   붙이지 않으면 같은 컨테이너의 재시도가 저장소에 묻지 않고 그 결과로 바로 실패한다(#104의 재시도가 6초 만에 같은 오류로 끝난 원인).
# - 저장소가 잠깐보다 길게 멈출 때를 위해 간격을 30초, 60초로 늘린다.
# - 컴파일 오류처럼 다운로드와 상관없는 실패는 다시 시도하지 않고 바로 실패한다.
# - lockfile과 맞지 않는 의존성(--write-locks 누락)은 다시 해도 같으니 바로 실패하고 원인을 알린다.
# - Gradle 배포본 다운로드 실패는 gradle-wrapper.properties의 retries가 다시 시도한다.
# - 같은 컨테이너 안에서 두 번 실행하므로 1단계에서 받은 파일(~/.gradle)을 2단계가 그대로 쓴다.
set -eu

# 썸네일 파이프라인 테스트(PythonLinkThumbnailPipelineTest)가 python3로 가짜 파이프라인을 실행한다.
# 운영 이미지(backend/Dockerfile)와 같은 버전이다. 버전을 바꿀 때는 두 곳을 함께 바꾼다
apk add --no-cache python3=3.14.10-r2

GRADLE="./gradlew --no-daemon -Dorg.gradle.java.installations.auto-detect=false"
LOG=/tmp/compile.log
DOWNLOAD_ERROR='Could not resolve|was not found in any of the following sources|Could not GET|Could not HEAD|Read timed out|Connection reset|Connect timed out'

attempt=1
REFRESH=""
while :; do
  if $GRADLE $REFRESH -I /ci/resolve-test-dependencies.gradle testClasses ciResolveTestDependencies > "$LOG" 2>&1; then
    cat "$LOG"
    break
  fi
  cat "$LOG"
  if grep -q 'not part of the dependency lock state' "$LOG"; then
    echo "::error::의존성이 gradle.lockfile과 다릅니다. backend에서 ./gradlew dependencies --write-locks 로 lockfile을 다시 만들어 커밋하세요"
    exit 1
  fi
  if [ "$attempt" -ge 3 ] || ! grep -Eq "$DOWNLOAD_ERROR" "$LOG"; then
    exit 1
  fi
  wait=$((attempt * 30))
  echo "::warning::의존성 다운로드 실패 (${attempt}번째). ${wait}초 뒤 저장소에 다시 물어 시도합니다"
  attempt=$((attempt + 1))
  REFRESH="--refresh-dependencies"
  sleep "$wait"
done

exec $GRADLE test
