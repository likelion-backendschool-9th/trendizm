"""PythonLinkThumbnailPipelineTest용 가짜 파이프라인. 실제 파일(python/ranking/youtube)과 이름만 같고 YouTube에 접속하지 않는다.

주소마다 환경 변수 PLATFORM_YOUTUBE_DATA_API_KEY 값을 그 주소의 결과로 낸다(백엔드가 YouTube 키를 넘기는지 확인).
"""

import json
import os
import sys

urls = json.loads(sys.stdin.buffer.read())["urls"]
key = os.environ.get("PLATFORM_YOUTUBE_DATA_API_KEY", "")
print(json.dumps({"imageUrls": {url: key for url in urls}}))
