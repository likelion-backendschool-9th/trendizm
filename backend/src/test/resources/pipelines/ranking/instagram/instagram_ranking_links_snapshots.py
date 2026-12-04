"""PythonLinkThumbnailPipelineTest용 가짜 파이프라인. 실제 파일(python/ranking/instagram)과 이름만 같고 수집 서비스에 접속하지 않는다.

입력({"urls": [...]})의 첫 주소에 따라 동작이 바뀐다.
- https://fake/exit: 표준 오류에 쓰고 종료 코드 3
- https://fake/garbage: JSON이 아닌 출력
- https://fake/sleep: 두 번째 값을 파일 경로로 받는다. SIGTERM을 받으면 그 파일을 만들고 종료 코드 143. 받기 전까지 잔다
- https://fake/noisy: 표준 오류에 100KB(파이프 버퍼보다 많이)를 쓴 뒤 아래처럼 결과를 낸다
- https://fake/key: 환경 변수 RANKING_PLATFORM_KEY 값을 그 주소의 결과로 낸다(백엔드가 키를 넘기는지 확인)
- 그 밖: 주소마다 "{주소}#image". missing이 들어간 주소는 넣지 않고, 요청하지 않은 주소를 하나 더 넣는다
"""

import json
import os
import signal
import sys
import time

marker = None


def on_terminate(signum, frame):
    if marker:
        open(marker, "w").close()
    sys.exit(143)


signal.signal(signal.SIGTERM, on_terminate)
urls = json.loads(sys.stdin.buffer.read())["urls"]
first = urls[0]

if first == "https://fake/exit":
    print("일부러 실패", file=sys.stderr)
    sys.exit(3)
if first == "https://fake/garbage":
    print("JSON이 아닌 출력")
    sys.exit(0)
if first == "https://fake/sleep":
    marker = urls[1]
    time.sleep(60)
    sys.exit(0)
if first == "https://fake/key":
    print(json.dumps({"imageUrls": {first: os.environ.get("RANKING_PLATFORM_KEY", "")}}))
    sys.exit(0)
if first == "https://fake/noisy":
    for i in range(100):
        print("로그 %03d " % i + "x" * 1000, file=sys.stderr)

image_urls = {url: url + "#image" for url in urls if "missing" not in url and not url.startswith("https://fake/")}
image_urls["https://www.instagram.com/p/not-requested/"] = "https://cdn.example.com/not-requested.jpg"
print(json.dumps({"imageUrls": image_urls}))
