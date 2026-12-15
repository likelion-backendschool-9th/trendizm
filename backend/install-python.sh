#!/bin/sh
# 파이프라인(.py) 실행용 파이썬을 /opt/python에 설치하고 /usr/local/bin/python3로 연결한다(#317).
# 운영 이미지(backend/Dockerfile)와 CI 백엔드 테스트(.github/scripts/backend-test.sh)가 이 파일 하나를 같이 쓴다.
#
# Alpine 저장소(apk)에서 받지 않는 이유: 저장소는 브랜치마다 최신 수정판 하나만 남겨서, 정확한 버전으로 고정하면
# 새 수정판이 나오는 날 옛 버전을 받지 못해 CI와 배포가 함께 실패한다(2026-12-09, python3 3.14.10-r2 → 3.14.11-r0).
# 그래서 지워지지 않는 릴리스 파일(astral python-build-standalone, uv가 파이썬을 설치할 때 쓰는 파일)을
# 정확한 버전과 체크섬으로 받는다. Alpine용(musl) 빌드라 필요한 시스템 라이브러리는 musl libc뿐이다.
#
# 버전을 올릴 때(AGENTS.md 의존성 규칙: 공개 7일 지난 버전, 정확한 버전, 사용자 승인)
# 1. https://github.com/astral-sh/python-build-standalone/releases 에서 공개된 지 7일이 지난 릴리스를 고른다
# 2. 그 릴리스의 SHA256SUMS에서 아래 FILE 이름(버전과 릴리스 날짜만 바뀐다)의 값을 SHA256에 적는다
# 3. RELEASE, VERSION, SHA256 세 줄만 바꾼다
set -eu

RELEASE=20261201
VERSION=3.14.10
SHA256=9ecf72d5d85a8365e2d981eeb36bc6a9d16c1de371ef7c3fb9d07eee0ee4f6e0

FILE="cpython-${VERSION}+${RELEASE}-x86_64-unknown-linux-musl-install_only_stripped.tar.gz"
URL="https://github.com/astral-sh/python-build-standalone/releases/download/${RELEASE}/cpython-${VERSION}%2B${RELEASE}-x86_64-unknown-linux-musl-install_only_stripped.tar.gz"
ARCHIVE="/tmp/${FILE}"

# 받다가 잠깐 끊기면 세 번까지 다시 받는다
attempt=1
until wget -q -O "$ARCHIVE" "$URL"; do
  if [ "$attempt" -ge 3 ]; then
    echo "파이썬을 받지 못했습니다: $URL" >&2
    exit 1
  fi
  attempt=$((attempt + 1))
  sleep 10
done

# 체크섬이 다르면(파일이 바뀌었으면) 설치하지 않고 실패한다
echo "${SHA256}  ${ARCHIVE}" > "${ARCHIVE}.sha256"
sha256sum -c "${ARCHIVE}.sha256"
rm -f "${ARCHIVE}.sha256"

mkdir -p /opt
tar -xzf "$ARCHIVE" -C /opt
rm -f "$ARCHIVE"

# 파이프라인은 표준 라이브러리만 쓴다. 화면(tkinter·idle)과 패키지 설치(pip) 관련 파일은 지운다
cd /opt/python
rm -rf lib/tcl* lib/tk* lib/itcl* lib/libtcl* lib/libtk* \
  lib/python3.*/tkinter lib/python3.*/idlelib lib/python3.*/turtledemo lib/python3.*/ensurepip \
  lib/python3.*/site-packages/pip lib/python3.*/site-packages/pip-* \
  bin/idle3* bin/pip*

ln -sf /opt/python/bin/python3 /usr/local/bin/python3
python3 --version
