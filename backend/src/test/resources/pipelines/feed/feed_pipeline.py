"""PythonFeedPipelineTest용 가짜 피드 수집 파이프라인. 실제 파일(python/feed/feed_pipeline.py)과 이름만 같고 외부에 접속하지 않는다.

테스트가 임시 Python 폴더의 feed/에 복사해 실행한다. 결과 폴더는 그 Python 폴더의 cache/feeds_20261206_153000이다.
입력({"links": [...], "clusters": [...]})의 첫 링크 externalId에 따라 동작이 바뀐다.
- exit: 표준 오류에 쓰고 종료 코드 3
- badfolder: 결과 폴더 이름이 형식과 다른 결과를 낸다
- sleep: 그 링크의 url을 파일 경로로 받는다. SIGTERM을 받으면 그 파일을 만들고 종료 코드 143. 받기 전까지 잔다
- 그 밖: 링크마다 feed.csv 한 줄과 썸네일(가짜 JPEG)을 만든다
  - title: 링크의 title, profile_name: 받은 환경 변수 이름(정렬, 공백으로 구분)
  - clusters: 받은 기존 클러스터 + "쉼표, 있는 이름"을 차례로 연관도 90, 80, 70...으로 쓴다([{"name", "relevance"}, ...])
  - 표준 오류에 처음에 "ready {n}/{n}"을, 링크마다 "progress {i}/{n}"을 쓴다. title이 "실패"인 링크는 그 앞에 실제 파이프라인과 같은
    형식의 "[실패] ..." 줄도 쓴다
  - 끝에 열이 모자란 줄, clusters가 JSON 배열이 아닌 줄, clusters가 예전 형식(이름만 있는 배열)인 줄을 하나씩 더 쓴다
"""

import csv
import json
import os
import signal
import sys
import time
from pathlib import Path

marker = None


def on_terminate(signum, frame):
    if marker:
        open(marker, "w").close()
    sys.exit(143)


signal.signal(signal.SIGTERM, on_terminate)
payload = json.loads(sys.stdin.buffer.read())
links = payload["links"]
first = links[0]["externalId"]

if first == "exit":
    print("일부러 실패", file=sys.stderr)
    sys.exit(3)
if first == "badfolder":
    print(json.dumps({"folder": "../outside", "rows": 0, "errors": 0}))
    sys.exit(0)
if first == "sleep":
    marker = links[0]["url"]
    time.sleep(60)
    sys.exit(0)

folder = Path(__file__).resolve().parent.parent / "cache" / "feeds_20261206_153000"
(folder / "thumbnails").mkdir(parents=True, exist_ok=True)
environment = " ".join(sorted(os.environ))
clusters = [{"name": name, "relevance": 90 - 10 * index}
            for index, name in enumerate(payload["clusters"] + ["쉼표, 있는 이름"])]
print("ready %d/%d" % (len(links), len(links)), file=sys.stderr)
with open(folder / "feed.csv", "w", encoding="utf-8", newline="") as f:
    writer = csv.writer(f)
    writer.writerow(["platform", "external_id", "format", "title", "profile_name", "thumbnail_file", "source_url",
                     "duration_seconds", "clusters", "view_count", "published_at"])
    for index, link in enumerate(links, 1):
        thumbnail = "%s_%s.jpg" % (link["platform"], link["externalId"])
        (folder / "thumbnails" / thumbnail).write_bytes(b"\xff\xd8\xff" + b"fake")
        writer.writerow([link["platform"], link["externalId"], "SHORT", link["title"], environment, thumbnail,
                         link["url"], "34", json.dumps(clusters, ensure_ascii=False),
                         "100", link["publishedAt"] or ""])
        if link["title"] == "실패":
            print('[실패] %s %s (analysis): Gemini 분석 → HTTP 403 {"error": "(거절): 이유"}'
                  % (link["platform"], link["externalId"]), file=sys.stderr)
        print("progress %d/%d" % (index, len(links)), file=sys.stderr)
    f.write("youtube,short\r\n")
    writer.writerow(["x", "1", "LONG", "제목", "", "", "https://x.com/i/status/1", "", "not json", "", ""])
    writer.writerow(["x", "2", "LONG", "제목", "", "", "https://x.com/i/status/2", "", '["방어회"]', "", ""])
print("로그 한 줄", file=sys.stderr)
print(json.dumps({"folder": folder.name, "rows": len(links) + 3, "errors": 1}))
