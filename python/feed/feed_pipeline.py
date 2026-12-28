#!/usr/bin/env python3
"""트렌드 피드 수집 파이프라인. 순위 링크의 영상을 모아 Gemini로 분석하고 feed.csv를 만든다.

백엔드가 실행한다: POST /api/admin/feeds → FeedCollectServiceImpl → PythonFeedPipeline
- 입력(표준 입력, JSON):
    {"links": [{"platform": "youtube|instagram|x|tiktok", "externalId": "...", "url": "순위 링크 주소",
                "title": "...", "description": "...", "publishedAt": "2026-12-06T15:30:00"}, ...],
     "clusters": ["기존 클러스터 이름", ...]}
  링크는 백엔드가 이미 고른 것이다(영상 게시물 주소만, 같은 영상은 하나로, 이미 피드에 있는 영상은 뺐다).
  publishedAt은 한국 시각이고 모르면 null이다. clusters는 최근에 만든 것부터 온다.
- 출력(표준 출력, JSON): {"folder": "feeds_YYYYMMDD_HHmmSS", "rows": feed.csv 줄 수, "errors": 처리하지 못한 영상 수}
- 진행 상황은 표준 오류에 "progress {처리}/{전체}" 줄로 낸다(백엔드가 상태 화면의 analyzedCount로 쓴다). 영상 정보
  모으기가 끝나고 분석을 시작할 때는 "ready {정보를 받은 수}/{전체}" 줄을 한 번 낸다. 다른 줄은 로그이고, 백엔드가 고치지 않고 관리자 화면에 보여 준다.
  영상마다 분석이 끝나면 "[완료] ..." 한 줄, 처리하지 못하면 "[실패] {플랫폼} {ID} ({단계}): {이유}" 한 줄을 남긴다(백엔드가 이유를 읽어 묶는다).
- 종료 코드: 0 끝남(처리하지 못한 영상이 있어도), 1 결과 폴더를 만들지 못하는 등 중단, 2 입력 형식·Gemini 키 없음, 143 SIGTERM
- 표준 라이브러리만 쓴다(pip 패키지 없음).

결과 폴더: python/cache/feeds_YYYYMMDD_HHmmSS (한국 시각, 이 파일 기준 ../cache)
- links.json: 받은 입력 그대로
- metadata.csv: 링크마다 순위 링크 값(title, url, description, published_at)과 플랫폼에서 받은 영상 정보
- videos/: 받은 영상. 분석이 끝나면 지운다(YouTube는 받지 않고 Gemini가 주소로 직접 본다)
- thumbnails/{platform}_{external_id}.{jpg|png|webp|gif}: 썸네일. 백엔드가 확인한 뒤 /images/feeds로 복사한다
- feed.csv: 피드 한 줄에 영상 하나(UTF-8, 열은 FEED_COLUMNS). 백엔드가 차례로 저장한다.
  clusters 열은 요소 이름과 연관도의 JSON 배열이다: [{"name": "방어회", "relevance": 95}, ...] (연관도 높은 순, MAX_CLUSTERS개까지)
- analysis.json: 영상마다 Gemini가 뽑은 요소(이름과 연관도)와 한 줄 요약, 판단 근거 basis(검토용)
- errors.json: 처리하지 못한 영상과 단계, 이유
- summary.json: 개수, Gemini 토큰, 긴 영상의 미리보기 유무 수, Instagram·TikTok 호출 코드가 남긴 사용량(sources), X API 요청 수
Gemini 분석 결과는 python/cache/feed_analysis_cache.jsonl에도 영상마다 한 줄씩 덧붙여 남긴다. 중간에 멈춰 다시 실행하면
이미 분석한 영상은 다시 분석하지 않는다(요금이 다시 나가지 않는다). 연관도가 없는 예전 형식(이름 목록)으로 보관한 결과는 다시 분석한다.
예전 보관 파일(feed_analysis_cache.json, JSON 하나)만 있으면 처음 실행할 때 그 내용으로 새 파일을 만든다(예전 파일은 그대로 둔다).

플랫폼별 영상 정보와 영상
- YouTube: YouTube Data API videos.list(키 PLATFORM_YOUTUBE_DATA_API_KEY, 50개씩). 가로세로는 player의
  embedWidth·embedHeight(maxHeight를 줘야 나온다). 영상은 받지 않고 Gemini에 주소를 넘긴다(공개 영상만 된다).
- Instagram·TikTok: 영상 정보를 받는 호출 코드(키 RANKING_PLATFORM_KEY)는 저장소에 넣지 않고 같은 폴더의
  other_sources.py(SOURCES_FILE, .gitignore)에 둔다. 파일이 없으면 Instagram·TikTok
  영상만 처리하지 못한 영상(errors.json)으로 남고 나머지는 그대로 돈다. 사진 게시물은 처리하지 않는다.
- X: X API v2 GET /2/tweets(토큰 PLATFORM_X_BEARER_TOKEN, 100개씩). 조회수는 영상의 재생 수(media public_metrics.view_count).
영상·썸네일은 https이고 플랫폼 CDN 호스트(DOWNLOAD_HOSTS)인 주소만 받는다. 리다이렉트할 때마다 다시 확인한다.

형식(format): 세로(높이 > 너비)이면서 180초 이하면 SHORT, 아니면 LONG. 가로세로나 길이를 모르면 LONG.
플랫폼이 주지 않은 가로세로·길이는 받은 MP4 파일의 머리(moov)에서 읽는다. LONG 영상은 Gemini에 낮은 해상도(low)로 넘긴다.

긴 영상(10분 초과, PREVIEW_MIN_SECONDS): 영상 전체를 보지 않는다. 앞 3분(PREVIEW_WINDOW_SECONDS)만 넘기고, Gemini가 그 안에
영상 속 미리보기 구간("미리보기", "영상 요약" 같은 안내나 본편 장면을 짧게 이어 붙인 구간)이 있는지 판단한다.
있으면 미리보기 구간까지만 보고(basis preview), 없으면 영상 장면은 쓰지 않고 게시물 제목·설명만 보고(basis description) 요소를 뽑는다.
길이를 모르는 영상은 전체를 넘긴다. 근거는 analysis.json과 분석 보관 파일의 basis에 남는다(그 밖의 영상은 video).
미리보기로 판단했으면 그렇게 본 근거(preview_evidence)와 끝 시각(preview_end)도 남는다. 판단은 Gemini가 하므로 가끔 틀린다
(처음부터 본편인 영상, 연출한 도입부나 제목 화면을 미리보기로 보는 등).

클러스터: Gemini가 영상을 보고 뽑은 세부 요소(추천 알고리즘의 내부 태그처럼). 해시태그가 아니다.
지명·가게·메뉴·제품·작품·인물 이름처럼 영상을 가르는 것만 뽑고, 겉모습·촬영 장소 종류·분위기·영상 형식이나
일상·음식·게임 같은 넓은 분류는 뽑지 않는다(ELEMENT_RULES).
기존 클러스터 이름은 같은 뜻일 때만 글자 그대로 쓰게 하고, 영상과 관계없는 기존 이름은 쓰지 않게 한다(SYSTEM_INSTRUCTION).
이름은 제어 문자와 앞뒤 공백만 지운다(#·가운데 공백·대소문자는 그대로). 50자를 넘는 이름은 버린다. 백엔드(Cluster.normalizeName)와 같다.
요소마다 연관도(relevance, 1~100)도 받는다. 그 요소가 영상의 중심 내용과 얼마나 가까운지이고(RELEVANCE_RULE), 피드 목록에서
회원 취향과 맞춰 볼 때 쓴다. 같은 이름이 두 번 나오면 높은 연관도 하나만 두고, 연관도 높은 순으로 MAX_CLUSTERS개까지 남긴다(rank_clusters).

종료 신호(SIGTERM, Ctrl+C)를 받으면 Instagram·TikTok 호출 코드가 시작한 실행을 중단(abort)하고 끝낸다. 중단하지 않으면 계속 돌고
요금이 나간다.

키는 출력하지 않는다. YouTube 요청 주소에는 키가 들어 있어서 주소도 로그에 남기지 않는다.

손으로 실행해 보기(저장소 루트에서, 키 네 개를 환경 변수로 설정한 셸):
  echo '{"links": [{"platform": "youtube", "externalId": "f1-BaZrAS64",
         "url": "https://www.youtube.com/shorts/f1-BaZrAS64"}], "clusters": []}' | python3 -I python/feed/feed_pipeline.py
"""

import concurrent.futures
import csv
import importlib.util
import json
import math
import os
import re
import signal
import struct
import sys
import threading
import time
import types
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timedelta, timezone
from pathlib import Path

KST = timezone(timedelta(hours=9))
PYTHON_DIR = Path(__file__).resolve().parent.parent
CACHE_DIR = PYTHON_DIR / "cache"
ANALYSIS_CACHE = CACHE_DIR / "feed_analysis_cache.jsonl"
LEGACY_ANALYSIS_CACHE = CACHE_DIR / "feed_analysis_cache.json"

GEMINI_KEY_ENV = "GEMINI_API_KEY"
SOURCES_KEY_ENV = "RANKING_PLATFORM_KEY"
YOUTUBE_KEY_ENV = "PLATFORM_YOUTUBE_DATA_API_KEY"
X_TOKEN_ENV = "PLATFORM_X_BEARER_TOKEN"

PLATFORMS = ("youtube", "instagram", "x", "tiktok")
PLATFORM_LABELS = {"youtube": "YouTube", "instagram": "Instagram", "x": "X", "tiktok": "TikTok"}
EXTERNAL_ID = re.compile(r"^[A-Za-z0-9_-]{1,64}$")

FEED_COLUMNS = ["platform", "external_id", "format", "title", "profile_name", "thumbnail_file", "source_url",
                "duration_seconds", "clusters", "view_count", "published_at"]
METADATA_COLUMNS = ["platform", "external_id", "url", "title", "description", "published_at", "video_file",
                    "platform_title", "profile_name", "duration_seconds", "width", "height", "view_count",
                    "platform_published_at", "metadata_error"]

# Instagram·TikTok 호출 코드. 저장소에 넣지 않는다(load_sources 주석)
SOURCES_FILE = Path(__file__).resolve().with_name("other_sources.py")
SOURCE_PLATFORMS = ("instagram", "tiktok")

# YouTube Data API
YOUTUBE_API = "https://www.googleapis.com/youtube/v3/videos"
YOUTUBE_BATCH = 50

# X API (pay-per-use: 게시물 1건 $0.005, 같은 게시물은 UTC 하루 안에 한 번만 센다. 2026-12-06 확인)
X_API = "https://api.x.com/2/tweets"
X_BATCH = 100
X_PRICE_USD = 0.005
# 영상 화질(비트레이트) 상한. 높은 화질은 파일이 커서 받기·올리기가 오래 걸리고, Gemini는 낮은 해상도로 본다
X_MAX_BITRATE = 2_500_000

# Gemini
GEMINI_BASE = "https://generativelanguage.googleapis.com"
GEMINI_MODEL = "gemini-3.5-flash-lite"
GEMINI_API_REVISION = "2026-05-20"
GEMINI_MAX_OUTPUT_TOKENS = 2048
GEMINI_TIMEOUT_SECONDS = 600
GEMINI_FILE_WAIT_SECONDS = 600
# 피드 하나에 남기는 요소 수. Gemini는 3~15개를 뽑고, 연관도 높은 순으로 이만큼만 남긴다(곁가지 요소로 피드가 묶이지 않게)
MAX_CLUSTERS = 10
RELEVANCE_MIN = 1
RELEVANCE_MAX = 100
CLUSTER_NAME_MAX = 50
# 프롬프트에 넣는 기존 이름 수 상한. 이름 하나가 2~5토큰이라 1000개면 영상 1분(약 5천 토큰)보다 적다
MAX_PROMPT_CLUSTERS = 1000
MAX_CONTEXT_CHARS = 2000
# 이 길이(초)를 넘는 영상은 영상 전체를 보지 않고 앞부분(PREVIEW_WINDOW_SECONDS)만 넘겨, 그 안의 미리보기(preview) 구간으로만
# 판단한다. 미리보기가 없으면 영상 장면은 쓰지 않고 제목·설명으로 판단한다(PREVIEW_SYSTEM_INSTRUCTION).
# 긴 영상은 하나가 쇼츠 수십 개 값이 들고(1초에 약 90토큰), 3시간이 넘으면 입력 한도를 넘어 분석하지 못한다
PREVIEW_MIN_SECONDS = 600
# 미리보기를 찾을 앞부분 길이(초). Gemini에 이만큼만 잘라 넘긴다(video의 processing end_offset). 약 1만 6천 토큰
PREVIEW_WINDOW_SECONDS = 180

ROLE = "너는 동영상 플랫폼(YouTube, Instagram, TikTok, X) 추천 알고리즘이 영상마다 붙이는 내부 요소 태그를 만든다. "
# 요소는 세부 요소만 뽑는다. 겉모습·촬영 장소 종류·분위기·영상 형식이나 넓은 분류(일상·음식·게임 등)는 여러 영상에 두루 붙어서
# 영상을 가르지 못한다(2026-12-06 전체 실행에서 릴스·일상·여성·실내 같은 이름이 상위를 차지했다)
ELEMENT_RULES = (
    "요소는 이 영상을 다른 영상과 가르는 구체적인 특징이다: 지역·동네·장소 이름, 가게·업종, 음식·메뉴, 제품·브랜드, "
    "작품·게임·방송 프로그램 이름, 인물·캐릭터·그룹 이름, 구체적인 활동·행동, 사건·이슈, 밈·챌린지 이름, 구체적인 주제 같은 것이다. "
    "다음은 요소로 쓰지 않는다: 성별·나이·외모 같은 인물의 겉모습, 영상의 주제가 아닌데 화면에 보이는 옷·소품·가구, "
    "실내·야외·거실 같은 촬영 장소의 종류, 즐거움·귀여움·감동 같은 분위기·감정, 릴스·숏폼·쇼츠·브이로그 같은 영상 형식, "
    "일상·유머·음식·맛집·먹방·게임·예능·음악처럼 여러 영상에 두루 붙는 넓은 분류.\n"
    "예: 청주 강서동 횟집에서 방어회를 먹는 영상이면 청주, 강서동, 횟집, 방어회, 해산물, 술안주, 겨울 제철 음식처럼 뽑고 "
    "음식, 맛집, 먹방, 일상, 여성, 실내는 쓰지 않는다.\n"
    "요소마다 짧은 한국어 명사(구)로 쓰고 해시태그 기호(#)는 붙이지 않는다. 브랜드·지명·인물 같은 고유명사는 원래 표기를 쓴다. "
    "요소는 확인되는 만큼 3개에서 15개를 뽑는다.\n"
)
RELEVANCE_RULE = (
    "요소마다 name에 이름을, relevance에 그 요소가 이 영상의 중심 내용과 얼마나 가까운지를 1에서 100 사이 정수로 쓴다. "
    "영상 전체가 그 요소에 관한 것이면 100에 가깝고, 잠깐 나오거나 곁가지인 요소일수록 낮다.\n"
)
SYSTEM_INSTRUCTION = (
    ROLE
    + "영상의 화면, 소리, 말, 화면 속 글자를 보고, 이 영상을 비슷한 영상과 묶거나 관심 있을 사람에게 추천할 때 쓸 특징 요소를 뽑는다. "
    + ELEMENT_RULES
    + RELEVANCE_RULE
    + "기존 요소 목록은 이름 표기를 맞추는 데만 쓴다. 먼저 영상에서 요소를 찾고, 찾은 요소와 뜻이 같은 이름이 목록에 있을 때만 "
    "그 이름을 글자 그대로 쓴다. 목록에 없으면 새 이름을 만든다. 영상에서 확인되지 않는 요소는 목록에 있어도 쓰지 않는다. "
    "목록에서 고르는 것이 아니다.\n"
    "게시물 제목·글은 영상 내용을 이해하는 참고로만 쓴다. 해시태그나 문장을 그대로 옮기지 않고, 영상에서 확인되지 않는 내용은 넣지 않는다.\n"
    "summary에는 영상 내용을 한국어 한 문장으로 쓴다."
)
# 긴 영상(PREVIEW_MIN_SECONDS 초과): 앞부분의 미리보기 구간, 없으면 게시물 제목·글 하나만 근거로 쓴다
PREVIEW_SYSTEM_INSTRUCTION = (
    ROLE
    + "이 영상은 길어서 영상 전체가 아니라 앞부분만 받는다. 요소는 아래 근거 하나로만 뽑는다. "
    "이 영상을 비슷한 영상과 묶거나 관심 있을 사람에게 추천할 때 쓸 특징 요소를 뽑는다.\n"
    "1. 앞부분에 이 영상의 미리보기(preview) 구간이 있는지 먼저 확인한다. 미리보기는 본편 내용을 짧게 먼저 보여 주는 구간이다. "
    "'미리보기', 'preview', '영상 요약', '하이라이트', '예고' 같은 자막·말로 알리거나, 본편 장면을 짧게 이어 붙여 보여 준다. "
    "채널 로고, 인사, 오프닝, 광고, 본편 시작은 미리보기가 아니다.\n"
    "2. 미리보기가 있으면 basis를 preview로 하고, 미리보기 구간의 화면, 소리, 말, 화면 속 글자만 보고 요소를 뽑는다. "
    "미리보기가 끝난 뒤의 장면은 쓰지 않는다. 게시물 제목·글은 미리보기 내용을 이해하는 참고로만 쓴다.\n"
    "3. 미리보기가 없으면 basis를 description으로 하고, 영상 장면은 쓰지 않고 게시물 제목·글만 보고 요소를 뽑는다. "
    "해시태그나 문장을 그대로 옮기지 않고, 제목·글에서 확인되는 내용만 요소로 쓴다.\n"
    + ELEMENT_RULES
    + RELEVANCE_RULE
    + "기존 요소 목록은 이름 표기를 맞추는 데만 쓴다. 먼저 근거(미리보기 또는 제목·글)에서 요소를 찾고, 찾은 요소와 뜻이 같은 이름이 "
    "목록에 있을 때만 그 이름을 글자 그대로 쓴다. 목록에 없으면 새 이름을 만든다. 근거에서 확인되지 않는 요소는 목록에 있어도 쓰지 않는다. "
    "목록에서 고르는 것이 아니다.\n"
    "summary에는 근거로 본 내용(미리보기 또는 제목·글)을 한국어 한 문장으로 쓴다.\n"
    # 근거를 먼저 쓰게 하면 미리보기가 없는 영상(처음부터 본편)을 preview로 잘못 판단하는 일이 줄었다(2026-12-06 시험)
    "먼저 preview_evidence에 미리보기라고 본 근거를 쓴다: 미리보기임을 알리는 화면 속 글자나 말을 그대로 옮기고, "
    "알림이 없으면 이어 붙인 장면을 짧게 쓴다. preview_end에는 미리보기가 끝나는 시각(m:ss)을 쓴다. "
    "미리보기가 없으면 둘 다 빈 글자로 두고 basis를 description으로 한다."
)
CLUSTER_ITEM_SCHEMA = {
    "type": "object",
    "properties": {"name": {"type": "string"}, "relevance": {"type": "integer"}},
    "required": ["name", "relevance"],
}
ANALYSIS_SCHEMA = {
    "type": "object",
    "properties": {"clusters": {"type": "array", "items": CLUSTER_ITEM_SCHEMA}, "summary": {"type": "string"}},
    "required": ["clusters", "summary"],
}
# 근거(preview_evidence·preview_end)를 basis보다 먼저 쓰게 한다. 순서를 바꾸지 않는다
PREVIEW_ANALYSIS_SCHEMA = {
    "type": "object",
    "properties": {"preview_evidence": {"type": "string"}, "preview_end": {"type": "string"},
                   "basis": {"type": "string", "enum": ["preview", "description"]},
                   "clusters": {"type": "array", "items": CLUSTER_ITEM_SCHEMA}, "summary": {"type": "string"}},
    "required": ["preview_evidence", "preview_end", "basis", "clusters", "summary"],
}

# 받기
WORKERS = 4
HTTP_TIMEOUT_SECONDS = 90
RETRIES = 3
SHORT_MAX_SECONDS = 180
MAX_VIDEO_BYTES = 500 * 1024 * 1024
MAX_THUMBNAIL_BYTES = 5 * 1024 * 1024
DOWNLOAD_CHUNK = 1024 * 1024
DOWNLOAD_HOSTS = (
    "cdninstagram.com", "fbcdn.net",                                  # Instagram
    "tiktok.com", "tiktokcdn.com", "tiktokcdn-us.com", "tiktokcdn-eu.com",
    "tiktokv.com", "tiktokv.us", "tiktokv.eu", "ibyteimg.com",         # TikTok
    "twimg.com",                                                      # X
    "ytimg.com",                                                      # YouTube 썸네일
)
BROWSER_UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
              "Chrome/140.0 Safari/537.36")
IMAGE_TYPES = (("jpg", b"\xff\xd8\xff", 0), ("png", b"\x89PNG\r\n\x1a\n", 0), ("gif", b"GIF8", 0))
CONTROL = re.compile(r"[\x00-\x1f\x7f-\x9f]")

STOP = threading.Event()


class Terminated(Exception):
    """SIGTERM을 받았다. 백엔드가 시간 초과나 서버 종료로 멈출 때 보낸다"""


class ApiError(Exception):
    """외부 API 호출 실패. 메시지에 키나 키가 든 주소를 넣지 않는다"""

    def __init__(self, message, status=None):
        super().__init__(message)
        self.status = status


class ItemError(Exception):
    """영상 하나를 처리하지 못했다. stage는 단계(metadata, thumbnail, download, analysis 등)"""

    def __init__(self, stage, reason):
        super().__init__(reason)
        self.stage = stage
        self.reason = reason


def on_terminate(signum, frame):
    raise Terminated()


def log(message):
    print(message, file=sys.stderr, flush=True)


def now_kst():
    return datetime.now(KST)


# ---------------------------------------------------------------- HTTP

def http(method, url, headers=None, body=None, data=None, timeout=HTTP_TIMEOUT_SECONDS, retries=RETRIES,
         retry_unsent_only=False, name=None):
    """요청하고 (응답 헤더, 응답 본문 bytes)를 준다. 429·5xx·연결 오류는 retries번까지 다시 한다.
    body는 JSON으로 보낸다. retry_unsent_only면 처리됐을 수 있는 실패(5xx·연결 오류)는 다시 하지 않는다(실행 시작처럼 두 번 하면 요금이 두 번 나갈 때).
    name은 로그와 오류에 쓸 요청 이름이다(주소에 키가 들어 있을 수 있어서 주소는 쓰지 않는다)."""
    name = name or "%s %s" % (method, urllib.parse.urlsplit(url).path)
    request_headers = dict(headers or {})
    payload = data
    if body is not None:
        payload = json.dumps(body, ensure_ascii=False).encode("utf-8")
        request_headers["Content-Type"] = "application/json"
    for attempt in range(1, retries + 1):
        request = urllib.request.Request(url, data=payload, method=method, headers=request_headers)
        try:
            with urllib.request.urlopen(request, timeout=timeout) as response:
                return response.headers, response.read()
        except urllib.error.HTTPError as e:
            retryable = e.code == 429 or (e.code >= 500 and not retry_unsent_only)
            if not retryable or attempt == retries:
                detail = e.read(500).decode("utf-8", "replace").replace("\n", " ")
                raise ApiError("%s → HTTP %d %s" % (name, e.code, detail), e.code) from None
        except (urllib.error.URLError, TimeoutError, ConnectionError, OSError) as e:
            if retry_unsent_only or attempt == retries:
                raise ApiError("%s → %s" % (name, getattr(e, "reason", e))) from None
        wait = 5 * 2 ** (attempt - 1)
        log("요청 실패(%d/%d), %d초 뒤 다시 시도: %s" % (attempt, retries, wait, name))
        time.sleep(wait)


def http_json(method, url, **kwargs):
    headers, content = http(method, url, **kwargs)
    if not content:
        return headers, None
    try:
        return headers, json.loads(content)
    except ValueError:
        raise ApiError("%s → JSON이 아닌 응답" % (kwargs.get("name") or url.split("?")[0])) from None


def allowed_download(url):
    try:
        parts = urllib.parse.urlsplit(url)
    except ValueError:
        return False
    host = (parts.hostname or "").lower()
    return parts.scheme == "https" and any(host == h or host.endswith("." + h) for h in DOWNLOAD_HOSTS)


class CheckedRedirect(urllib.request.HTTPRedirectHandler):
    """리다이렉트할 때마다 이동할 주소도 https·허용 호스트인지 확인한다"""

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        if not allowed_download(newurl):
            raise urllib.error.URLError("허용하지 않은 주소로 이동하려 함: %s" % urllib.parse.urlsplit(newurl).hostname)
        return super().redirect_request(req, fp, code, msg, headers, newurl)


DOWNLOADER = urllib.request.build_opener(CheckedRedirect)


def download(url, target, max_bytes, headers=None):
    """주소의 파일을 target에 받는다(https·허용 호스트만). max_bytes를 넘으면 지우고 실패. 실패하면 ItemError 대신 ApiError"""
    if not isinstance(url, str) or not allowed_download(url):
        host = urllib.parse.urlsplit(url).hostname if isinstance(url, str) else None
        raise ApiError("받을 수 없는 주소(https·플랫폼 CDN이 아님): %s" % host)
    partial = target.with_name(target.name + ".part")
    for attempt in range(1, 3):
        request = urllib.request.Request(url, headers={"User-Agent": BROWSER_UA, **(headers or {})})
        try:
            with DOWNLOADER.open(request, timeout=HTTP_TIMEOUT_SECONDS) as response, open(partial, "wb") as out:
                length = response.headers.get("Content-Length")
                if length and length.isdigit() and int(length) > max_bytes:
                    raise ApiError("파일이 너무 큽니다(%s바이트, 상한 %d)" % (length, max_bytes))
                size = 0
                while True:
                    if STOP.is_set():
                        raise ApiError("멈춤")
                    chunk = response.read(DOWNLOAD_CHUNK)
                    if not chunk:
                        break
                    size += len(chunk)
                    if size > max_bytes:
                        raise ApiError("파일이 너무 큽니다(상한 %d바이트)" % max_bytes)
                    out.write(chunk)
            if size == 0:
                raise ApiError("빈 파일")
            partial.replace(target)
            return size
        except urllib.error.HTTPError as e:
            partial.unlink(missing_ok=True)
            if e.code < 500 or attempt == 2:
                raise ApiError("HTTP %d" % e.code, e.code) from None
        except (urllib.error.URLError, TimeoutError, ConnectionError, OSError) as e:
            partial.unlink(missing_ok=True)
            if attempt == 2:
                raise ApiError(str(getattr(e, "reason", e))) from None
        except ApiError:
            partial.unlink(missing_ok=True)
            raise
        time.sleep(3)


def image_extension(path):
    """파일 앞부분으로 본 이미지 확장자(jpg·png·gif·webp). 이미지가 아니면 None"""
    with open(path, "rb") as f:
        head = f.read(16)
    for extension, magic, offset in IMAGE_TYPES:
        if head[offset:offset + len(magic)] == magic:
            return extension
    if head[:4] == b"RIFF" and head[8:12] == b"WEBP":
        return "webp"
    return None


# ---------------------------------------------------------------- MP4 머리

def _boxes(f, start, end):
    """[start, end) 안의 상자들 (종류, 내용 시작, 상자 끝)"""
    position = start
    while position + 8 <= end:
        f.seek(position)
        header = f.read(16)
        if len(header) < 8:
            return
        size, kind = struct.unpack(">I4s", header[:8])
        offset = 8
        if size == 1:
            if len(header) < 16:
                return
            size = struct.unpack(">Q", header[8:16])[0]
            offset = 16
        elif size == 0:
            size = end - position
        if size < offset:
            return
        yield kind, position + offset, min(position + size, end)
        position += size


def mp4_info(path):
    """MP4의 (길이 초, 가로, 세로). moov/mvhd의 길이와 영상 trak/tkhd의 가로세로. 모르면 None"""
    duration = width = height = None
    try:
        with open(path, "rb") as f:
            total = f.seek(0, os.SEEK_END)
            for kind, start, end in _boxes(f, 0, total):
                if kind != b"moov":
                    continue
                for kind2, start2, end2 in _boxes(f, start, end):
                    if kind2 == b"mvhd":
                        f.seek(start2)
                        body = f.read(32)
                        if body[0] == 1:
                            timescale, length = struct.unpack(">IQ", body[20:32])
                        else:
                            timescale, length = struct.unpack(">II", body[12:20])
                        if timescale:
                            duration = length / timescale
                    elif kind2 == b"trak" and width is None:
                        for kind3, start3, end3 in _boxes(f, start2, end2):
                            if kind3 == b"tkhd" and end3 - start3 >= 8:
                                f.seek(end3 - 8)
                                w, h = struct.unpack(">II", f.read(8))
                                if w >> 16 and h >> 16:
                                    width, height = w >> 16, h >> 16
                break
    except (OSError, struct.error, IndexError):
        pass
    return duration, width, height


# ---------------------------------------------------------------- 값 다듬기

def to_int(value):
    if isinstance(value, bool) or value is None:
        return None
    if isinstance(value, (int, float)):
        return int(round(value)) if value >= 0 else None
    if isinstance(value, str):
        text = value.strip()
        try:
            number = float(text)
        except ValueError:
            return None
        return int(round(number)) if number >= 0 else None
    return None


def platform_time(value):
    """플랫폼 시각(UTC ISO 문자열, 끝의 Z나 +00:00, 또는 epoch 초·밀리초) → 한국 시각 'YYYY-MM-DDTHH:MM:SS'. 모르면 None"""
    if value is None or isinstance(value, bool):
        return None
    try:
        if isinstance(value, (int, float)) or (isinstance(value, str) and value.strip().isdigit()):
            seconds = float(value)
            if seconds > 1e12:
                seconds /= 1000
            moment = datetime.fromtimestamp(seconds, tz=timezone.utc)
        elif isinstance(value, str):
            moment = datetime.fromisoformat(value.strip().replace("Z", "+00:00"))
            if moment.tzinfo is None:
                moment = moment.replace(tzinfo=timezone.utc)
        else:
            return None
    except (ValueError, OverflowError, OSError):
        return None
    return moment.astimezone(KST).replace(tzinfo=None).isoformat(timespec="seconds")


def local_time(value):
    """순위 링크의 게시일(이미 한국 시각) → 'YYYY-MM-DDTHH:MM:SS'. 모르면 None"""
    if not isinstance(value, str) or not value.strip():
        return None
    try:
        return datetime.fromisoformat(value.strip()).replace(tzinfo=None).isoformat(timespec="seconds")
    except ValueError:
        return None


def iso_duration(value):
    """ISO 8601 길이(PT1M5S, P1DT2H 등) → 초"""
    match = re.fullmatch(r"P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?)?", value or "")
    if not match or not any(match.groups()):
        return None
    days, hours, minutes, seconds = match.groups()
    return (int(days or 0) * 86400 + int(hours or 0) * 3600 + int(minutes or 0) * 60
            + int(round(float(seconds or 0))))


def first_line(text):
    if not isinstance(text, str):
        return None
    for line in text.splitlines():
        line = CONTROL.sub("", line).strip()
        if line:
            return line
    return None


def clean_text(text, limit):
    if not isinstance(text, str):
        return None
    cleaned = CONTROL.sub(lambda m: " " if m.group(0) in "\t\n\r" else "", text).strip()
    return cleaned[:limit] if cleaned else None


def normalize_cluster(name):
    """백엔드 Cluster.normalizeName과 같다: 제어 문자와 앞뒤 공백만 지운다. 비었거나 50자를 넘으면 None"""
    if not isinstance(name, str):
        return None
    cleaned = CONTROL.sub("", name).strip()
    if not cleaned or len(cleaned) > CLUSTER_NAME_MAX:
        return None
    return cleaned


def rank_clusters(items):
    """요소 목록([{"name", "relevance"}, ...])을 정리한다. 이름은 normalize_cluster로 정리하고, 이름이 맞지 않거나 연관도가
    수가 아닌 요소는 버린다. 연관도는 반올림해 RELEVANCE_MIN~RELEVANCE_MAX로 맞추고, 같은 이름은 높은 연관도 하나만 둔다.
    연관도 높은 순(같으면 처음 나온 순)으로 MAX_CLUSTERS개까지 준다. 이름 목록(예전 보관 형식)이면 빈 목록이다"""
    best = {}
    for item in items if isinstance(items, list) else []:
        if not isinstance(item, dict):
            continue
        name = normalize_cluster(item.get("name"))
        relevance = item.get("relevance")
        if (name is None or isinstance(relevance, bool) or not isinstance(relevance, (int, float))
                or not math.isfinite(relevance)):
            continue
        relevance = min(RELEVANCE_MAX, max(RELEVANCE_MIN, int(round(relevance))))
        if relevance > best.get(name, 0):
            best[name] = relevance
    ranked = sorted(best.items(), key=lambda pair: -pair[1])
    return [{"name": name, "relevance": relevance} for name, relevance in ranked[:MAX_CLUSTERS]]


def cluster_names(clusters):
    return [cluster["name"] for cluster in clusters]


def decide_format(meta):
    width, height, duration = meta.get("width"), meta.get("height"), meta.get("duration")
    if width and height and height > width and duration is not None and duration <= SHORT_MAX_SECONDS:
        return "SHORT"
    return "LONG"


# ---------------------------------------------------------------- 실행 상태

class Run:
    """한 번의 실행. 결과 폴더, 영상별 결과, 오류, 통계를 가진다. 여러 작업 스레드가 쓰므로 lock으로 지킨다"""

    def __init__(self, links, clusters):
        self.lock = threading.Lock()
        self.started = now_kst()
        self.folder = self._make_folder()
        self.videos = self.folder / "videos"
        self.thumbnails = self.folder / "thumbnails"
        self.videos.mkdir()
        self.thumbnails.mkdir()
        self.items = links
        self.total = len(links)
        self.done = 0
        self.rows = {}
        self.analyses = []
        self.errors = []
        self.warnings = []
        # 기존 이름(최근 것부터)과 이번에 새로 나온 이름. 프롬프트에는 새 이름부터 넣는다
        self.backend_clusters = [name for name in (normalize_cluster(c) for c in clusters) if name]
        self.known = set(self.backend_clusters)
        self.new_clusters = []
        self.cache = self._load_cache()
        self.stats = {
            # preview_found·preview_missing: 긴 영상 중 앞부분에 미리보기가 있었던 수와 없어서 제목·글로 판단한 수
            # video_seconds: Gemini에 넘긴 영상 길이 합(긴 영상은 앞부분만)
            "gemini": {"analyzed": 0, "from_cache": 0, "failed": 0, "input_tokens": 0, "output_tokens": 0,
                       "thought_tokens": 0, "preview_found": 0, "preview_missing": 0, "video_seconds": 0},
            "sources": {},
            "youtube_api": {"requests": 0},
            "x_api": {"requests": 0, "posts_requested": 0, "estimated_usd": 0.0},
            "thumbnail_missing": 0,
        }

    @staticmethod
    def _make_folder():
        CACHE_DIR.mkdir(parents=True, exist_ok=True)
        for _ in range(5):
            folder = CACHE_DIR / ("feeds_" + now_kst().strftime("%Y%m%d_%H%M%S"))
            try:
                folder.mkdir()
                return folder
            except FileExistsError:
                time.sleep(1)
        raise OSError("결과 폴더를 만들지 못했습니다(같은 이름이 계속 있음)")

    @staticmethod
    def _load_cache():
        """분석 보관 파일(JSONL, 한 줄에 {"key": 영상 키, "entry": 결과})을 읽는다. 같은 키가 여러 줄이면 뒤 줄을 쓴다.
        쓰다가 멈춰 끝 줄이 덜 쓰였거나 깨진 줄은 건너뛰고, 그 뒤에 덧붙인 줄이 이어 붙지 않게 파일을 한 키에 한 줄로 다시 쓴다.
        다시 분석해 같은 키가 쌓여 줄 수가 키 수의 2배를 넘어도 다시 쓴다. 파일이 없고 예전 형식만 있으면 그 내용으로 만든다"""
        cache = {}
        lines = 0
        rewrite = False
        try:
            with open(ANALYSIS_CACHE, encoding="utf-8") as f:
                for line in f:
                    lines += 1
                    try:
                        record = json.loads(line)
                    except ValueError:
                        rewrite = True
                        continue
                    if not line.endswith("\n"):
                        rewrite = True
                    if isinstance(record, dict) and isinstance(record.get("key"), str):
                        cache[record["key"]] = record.get("entry")
        except FileNotFoundError:
            cache = Run._load_legacy_cache()
            rewrite = bool(cache)
        except (OSError, ValueError) as e:
            log("분석 결과 보관 파일을 읽지 못해 새로 시작합니다: %s" % e)
            return {}
        if rewrite or lines > 2 * len(cache):
            try:
                temporary = ANALYSIS_CACHE.with_name(ANALYSIS_CACHE.name + ".tmp")
                with open(temporary, "w", encoding="utf-8") as f:
                    for key, entry in cache.items():
                        f.write(cache_line(key, entry))
                os.replace(temporary, ANALYSIS_CACHE)
            except OSError as e:
                log("분석 결과 보관 파일을 다시 쓰지 못했습니다: %s" % e)
        return cache

    @staticmethod
    def _load_legacy_cache():
        """예전 형식의 보관 파일(영상 키 → 결과인 JSON 하나). 없거나 읽지 못하면 빈 dict"""
        try:
            with open(LEGACY_ANALYSIS_CACHE, encoding="utf-8") as f:
                cache = json.load(f)
            return cache if isinstance(cache, dict) else {}
        except FileNotFoundError:
            return {}
        except (OSError, ValueError) as e:
            log("예전 분석 결과 보관 파일을 읽지 못했습니다: %s" % e)
            return {}

    def cached_analysis(self, item):
        """보관한 분석 결과. 요소를 하나도 쓸 수 없으면(연관도가 없는 예전 형식 포함) None이라 다시 분석한다"""
        with self.lock:
            entry = self.cache.get(cache_key(item))
        if not isinstance(entry, dict):
            return None
        clusters = rank_clusters(entry.get("clusters"))
        if not clusters:
            return None
        return {**entry, "clusters": clusters}

    def save_analysis(self, item, entry):
        """분석 결과를 보관 파일 끝에 한 줄 덧붙인다. 파일 전체를 다시 쓰지 않아서 결과가 쌓여도 한 번에 쓰는 양이 같고,
        잠금은 덧붙이는 동안만 잡는다. 쓰다가 멈춰 끝 줄이 깨지면 다음 실행이 그 줄만 건너뛴다(_load_cache)"""
        key = cache_key(item)
        line = cache_line(key, entry)
        with self.lock:
            self.cache[key] = entry
            with open(ANALYSIS_CACHE, "a", encoding="utf-8") as f:
                f.write(line)

    def prompt_clusters(self):
        with self.lock:
            names = list(reversed(self.new_clusters)) + self.backend_clusters
        return names[:MAX_PROMPT_CLUSTERS]

    def remember_clusters(self, names):
        """분석에서 나온 새 이름을 이번 실행의 다음 영상 프롬프트에 넣는다(같은 뜻을 다른 이름으로 만들지 않게)"""
        with self.lock:
            for name in filter(None, map(normalize_cluster, names)):
                if name not in self.known:
                    self.known.add(name)
                    self.new_clusters.append(name)

    def add_error(self, item, stage, reason):
        with self.lock:
            self.errors.append({"platform": item["platform"], "external_id": item["externalId"], "url": item["url"],
                                "stage": stage, "reason": str(reason)[:500]})
        log("[실패] %s %s (%s): %s" % (item["platform"], item["externalId"], stage, str(reason)[:300]))

    def add_warning(self, item, reason):
        with self.lock:
            self.warnings.append({"platform": item["platform"], "external_id": item["externalId"],
                                  "reason": str(reason)[:300]})

    def add_row(self, item, row, analysis):
        with self.lock:
            self.rows[cache_key(item)] = row
            self.analyses.append({"platform": item["platform"], "external_id": item["externalId"],
                                  "format": row["format"], "clusters": analysis["clusters"],
                                  "summary": analysis.get("summary"), "basis": analysis.get("basis", "video"),
                                  "preview_evidence": analysis.get("preview_evidence"),
                                  "preview_end": analysis.get("preview_end"),
                                  "from_cache": analysis.get("from_cache", False)})
        duration = "" if row["duration_seconds"] == "" else " %s초" % row["duration_seconds"]
        log("[완료] %s %s %s%s: %s" % (item["platform"], item["externalId"], row["format"], duration,
                                     ", ".join(cluster_names(analysis["clusters"]))))

    def finish_item(self):
        with self.lock:
            self.done += 1
            done = self.done
        log("progress %d/%d" % (done, self.total))

    def count(self, section, key, amount=1):
        with self.lock:
            self.stats[section][key] = self.stats[section].get(key, 0) + amount


def cache_key(item):
    return "%s:%s" % (item["platform"], item["externalId"])


def cache_line(key, entry):
    """분석 보관 파일(ANALYSIS_CACHE)의 한 줄. json.dumps는 줄바꿈을 이스케이프해서 결과 하나가 꼭 한 줄이다"""
    return json.dumps({"key": key, "entry": entry}, ensure_ascii=False) + "\n"


# ---------------------------------------------------------------- Instagram·TikTok 호출 코드

def load_sources():
    """Instagram·TikTok 호출 코드(SOURCES_FILE)를 파일 경로로 불러온다. python -I로 돌아서 같은 폴더의 파일을 import할 수 없다.
    호출 코드는 저장소에 넣지 않는다(.gitignore).
    돌려주는 값은 (모듈, None) 또는 (None, 쓸 수 없는 이유)다. 모듈은 아래를 지킨다.
    - start(platform, token, items, tools): 그 플랫폼(SOURCE_PLATFORMS) 영상들의 정보 받기를 시작하고 작업을 돌려준다.
      token은 SOURCES_KEY_ENV 값, tools는 TOOLS다. 시작하지 못하면 ApiError를 던진다
    - 작업.wait(): 끝날 때까지 기다린다
    - 작업.metadata(items): 영상 키(cache_key) → 정보 또는 ItemError. 정보는 dict로 caption, title, profile_name, duration,
      width, height, view_count, published_at, thumbnail_url, video_url, video_headers(영상을 받을 때 더 붙일 헤더)를 담는다
    - 작업.finished, 작업.abort(): 끝나기 전에 멈추면 abort로 시작한 실행을 중단한다(중단하지 않으면 계속 돌고 요금이 나간다)
    - 작업.usage(): summary.json의 sources.{platform}에 남길 사용량(dict)"""
    if not SOURCES_FILE.is_file():
        return None, "Instagram·TikTok 호출 코드(%s)가 없습니다" % SOURCES_FILE.name
    try:
        spec = importlib.util.spec_from_file_location("feed_other_sources", SOURCES_FILE)
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
    except Exception as e:
        return None, "Instagram·TikTok 호출 코드(%s)를 불러오지 못했습니다: %s" % (SOURCES_FILE.name, e)
    if not callable(getattr(module, "start", None)):
        return None, "Instagram·TikTok 호출 코드(%s)에 start가 없습니다" % SOURCES_FILE.name
    return module, None


# 호출 코드에 넘기는 공통 함수. 요청·다운로드 규칙(재시도, 로그에 키를 남기지 않기 등)을 파이프라인과 같게 쓰게 한다
TOOLS = types.SimpleNamespace(http=http, http_json=http_json, log=log, ApiError=ApiError, ItemError=ItemError,
                              cache_key=cache_key, first_line=first_line, to_int=to_int, platform_time=platform_time)


# ---------------------------------------------------------------- 플랫폼별 영상 정보

def youtube_metadata(run, key, items):
    metadata = {}
    for start in range(0, len(items), YOUTUBE_BATCH):
        batch = items[start:start + YOUTUBE_BATCH]
        query = {"part": "snippet,contentDetails,statistics,player", "maxHeight": "1080",
                 "id": ",".join(item["externalId"] for item in batch), "key": key}
        try:
            _, response = http_json("GET", YOUTUBE_API + "?" + urllib.parse.urlencode(query),
                                    name="YouTube videos.list")
        except ApiError as e:
            for item in batch:
                metadata[cache_key(item)] = ItemError("metadata", e)
            continue
        finally:
            run.count("youtube_api", "requests")
        found = {result.get("id"): result for result in (response or {}).get("items", []) if isinstance(result, dict)}
        for item in batch:
            result = found.get(item["externalId"])
            if result is None:
                metadata[cache_key(item)] = ItemError("metadata", "영상을 찾지 못했습니다(삭제·비공개)")
                continue
            snippet = result.get("snippet") or {}
            if snippet.get("liveBroadcastContent") in ("live", "upcoming"):
                metadata[cache_key(item)] = ItemError("metadata", "진행 중이거나 예정된 라이브입니다")
                continue
            player = result.get("player") or {}
            thumbnails = snippet.get("thumbnails") or {}
            thumbnail = next((thumbnails[size].get("url") for size in ("maxres", "standard", "high", "medium", "default")
                              if isinstance(thumbnails.get(size), dict) and thumbnails[size].get("url")), None)
            metadata[cache_key(item)] = {
                "caption": snippet.get("description"),
                "title": clean_text(snippet.get("title"), 255),
                "profile_name": snippet.get("channelTitle"),
                "duration": iso_duration((result.get("contentDetails") or {}).get("duration")),
                "width": to_int(player.get("embedWidth")),
                "height": to_int(player.get("embedHeight")),
                "view_count": to_int((result.get("statistics") or {}).get("viewCount")),
                "published_at": platform_time(snippet.get("publishedAt")),
                "thumbnail_url": thumbnail,
                "video_url": None,
                "video_headers": {},
            }
    return metadata


def x_metadata(run, token, items):
    metadata = {}
    for start in range(0, len(items), X_BATCH):
        batch = items[start:start + X_BATCH]
        query = {"ids": ",".join(item["externalId"] for item in batch),
                 "tweet.fields": "created_at,author_id,public_metrics",
                 "expansions": "attachments.media_keys,author_id",
                 "media.fields": "type,variants,duration_ms,width,height,preview_image_url,public_metrics",
                 "user.fields": "username,name"}
        run.count("x_api", "requests")
        run.count("x_api", "posts_requested", len(batch))
        try:
            _, response = http_json("GET", X_API + "?" + urllib.parse.urlencode(query),
                                    headers={"Authorization": "Bearer " + token}, name="X GET /2/tweets")
        except ApiError as e:
            for item in batch:
                metadata[cache_key(item)] = ItemError("metadata", e)
            continue
        response = response or {}
        includes = response.get("includes") or {}
        media = {m.get("media_key"): m for m in includes.get("media", []) if isinstance(m, dict)}
        users = {u.get("id"): u for u in includes.get("users", []) if isinstance(u, dict)}
        tweets = {t.get("id"): t for t in response.get("data", []) if isinstance(t, dict)}
        for item in batch:
            tweet = tweets.get(item["externalId"])
            if tweet is None:
                metadata[cache_key(item)] = ItemError("metadata", "게시물을 찾지 못했습니다(삭제·비공개)")
                continue
            keys = (tweet.get("attachments") or {}).get("media_keys") or []
            video = next((media[k] for k in keys if k in media and media[k].get("type") == "video"), None)
            if video is None:
                metadata[cache_key(item)] = ItemError("metadata", "영상이 없는 게시물입니다")
                continue
            variants = [v for v in video.get("variants") or []
                        if isinstance(v, dict) and v.get("content_type") == "video/mp4" and v.get("url")]
            if not variants:
                metadata[cache_key(item)] = ItemError("metadata", "받을 수 있는 MP4가 없습니다")
                continue
            variants.sort(key=lambda v: v.get("bit_rate") or 0)
            fitting = [v for v in variants if (v.get("bit_rate") or 0) <= X_MAX_BITRATE]
            chosen = (fitting or variants[:1])[-1]
            user = users.get(tweet.get("author_id")) or {}
            duration_ms = video.get("duration_ms")
            metadata[cache_key(item)] = {
                "caption": tweet.get("text"),
                "title": first_line(tweet.get("text")),
                "profile_name": user.get("username") or user.get("name"),
                "duration": duration_ms / 1000 if isinstance(duration_ms, (int, float)) else None,
                "width": to_int(video.get("width")),
                "height": to_int(video.get("height")),
                "view_count": to_int((video.get("public_metrics") or {}).get("view_count")),
                "published_at": platform_time(tweet.get("created_at")),
                "thumbnail_url": video.get("preview_image_url"),
                "video_url": chosen["url"],
                "video_headers": {},
            }
    with run.lock:
        run.stats["x_api"]["estimated_usd"] = round(run.stats["x_api"]["posts_requested"] * X_PRICE_USD, 4)
    return metadata


def collect_metadata(run, keys):
    """플랫폼마다 영상 정보를 모은다. 결과는 영상 키 → 정보(dict) 또는 ItemError.
    Instagram·TikTok은 호출 코드(load_sources)로 먼저 함께 시작하고, 기다리는 동안 YouTube·X API를 부른다"""
    by_platform = {platform: [item for item in run.items if item["platform"] == platform] for platform in PLATFORMS}
    metadata = {}
    jobs = {}
    try:
        waiting = [platform for platform in SOURCE_PLATFORMS if by_platform[platform]]
        if waiting:
            sources, problem = load_sources()
            if problem is None and not keys["sources"]:
                problem = "%s가 설정되지 않았습니다" % SOURCES_KEY_ENV
            for platform in waiting:
                items = by_platform[platform]
                if problem is not None:
                    for item in items:
                        metadata[cache_key(item)] = ItemError("metadata", problem)
                    continue
                try:
                    jobs[platform] = sources.start(platform, keys["sources"], items, TOOLS)
                except ApiError as e:
                    for item in items:
                        metadata[cache_key(item)] = ItemError("metadata", e)

        for platform, collector, key, key_name in (("youtube", youtube_metadata, keys["youtube"], YOUTUBE_KEY_ENV),
                                                   ("x", x_metadata, keys["x"], X_TOKEN_ENV)):
            items = by_platform[platform]
            if not items:
                continue
            if not key:
                for item in items:
                    metadata[cache_key(item)] = ItemError("metadata", "%s가 설정되지 않았습니다" % key_name)
                continue
            log("[%s] 영상 %d건의 정보를 받는 중" % (platform, len(items)))
            metadata.update(collector(run, key, items))

        for platform, job in jobs.items():
            items = by_platform[platform]
            try:
                job.wait()
                metadata.update(job.metadata(items))
            except ApiError as e:
                for item in items:
                    metadata.setdefault(cache_key(item), ItemError("metadata", e))
            run.stats["sources"][platform] = job.usage()
    finally:
        stopping = sys.exc_info()[0] in (Terminated, KeyboardInterrupt)
        for job in jobs.values():
            if not job.finished:
                if stopping:
                    # 중단 요청 중에 다시 신호를 받아도 중단 요청은 끝까지 보낸다
                    signal.signal(signal.SIGTERM, signal.SIG_IGN)
                    signal.signal(signal.SIGINT, signal.SIG_IGN)
                job.abort()
    return metadata


# ---------------------------------------------------------------- Gemini

class Gemini:
    def __init__(self, key):
        self.key = key

    def _headers(self, extra=None):
        return {"x-goog-api-key": self.key, **(extra or {})}

    def upload(self, path):
        """File API로 올리고 ACTIVE가 될 때까지 기다린다. 올린 파일 정보(name, uri)를 준다"""
        size = path.stat().st_size
        headers, _ = http("POST", GEMINI_BASE + "/upload/v1beta/files", body={"file": {"display_name": path.name}},
                          headers=self._headers({"X-Goog-Upload-Protocol": "resumable",
                                                 "X-Goog-Upload-Command": "start",
                                                 "X-Goog-Upload-Header-Content-Length": str(size),
                                                 "X-Goog-Upload-Header-Content-Type": "video/mp4"}),
                          name="Gemini 파일 올리기 시작")
        upload_url = headers.get("x-goog-upload-url")
        if not upload_url:
            raise ApiError("Gemini 파일 올리기 주소를 받지 못했습니다")
        with open(path, "rb") as f:
            _, content = http("POST", upload_url, data=f, retries=1, timeout=GEMINI_TIMEOUT_SECONDS,
                              headers=self._headers({"Content-Length": str(size), "X-Goog-Upload-Offset": "0",
                                                     "X-Goog-Upload-Command": "upload, finalize"}),
                              name="Gemini 파일 올리기")
        try:
            file = json.loads(content)["file"]
        except (ValueError, KeyError, TypeError):
            raise ApiError("Gemini 파일 올리기 응답 형식이 다릅니다") from None
        deadline = time.monotonic() + GEMINI_FILE_WAIT_SECONDS
        try:
            while file.get("state") == "PROCESSING":
                if STOP.is_set():
                    raise ApiError("멈춤")
                if time.monotonic() > deadline:
                    raise ApiError("Gemini 파일 처리가 %d초 안에 끝나지 않았습니다" % GEMINI_FILE_WAIT_SECONDS)
                time.sleep(5)
                _, file = http_json("GET", GEMINI_BASE + "/v1beta/" + file["name"], headers=self._headers(),
                                    name="Gemini 파일 상태")
            if file.get("state") != "ACTIVE":
                raise ApiError("Gemini 파일 처리 실패: %s" % file.get("state"))
        except BaseException:
            self.delete(file)
            raise
        return file

    def delete(self, file):
        try:
            http("DELETE", GEMINI_BASE + "/v1beta/" + file["name"], headers=self._headers(), retries=2,
                 name="Gemini 파일 지우기")
        except (ApiError, KeyError, TypeError) as e:
            log("Gemini 파일을 지우지 못했습니다(48시간 뒤 저절로 지워진다): %s" % e)

    def analyze(self, video, context, existing, preview=False):
        """영상(video: interactions API의 video 입력)을 분석해 clusters, summary, basis, 토큰 수(input·output·thought)를 준다.
        preview면 긴 영상의 앞부분만 받은 것이다(PREVIEW_SYSTEM_INSTRUCTION). basis는 근거: video(영상 전체), preview(앞부분의
        미리보기 구간), description(미리보기가 없어 제목·글). 생각 토큰(total_thought_tokens)은 출력 토큰에 들어 있지 않고
        따로 오지만 출력 요금으로 청구된다"""
        text = "기존 요소 목록: " + json.dumps(existing, ensure_ascii=False)
        if context:
            # 미리보기가 없는 긴 영상은 제목·글이 근거가 되므로 "참고용"이라고 하지 않는다
            text += ("\n게시물 제목·글:\n" if preview else "\n게시물 제목·글(참고용):\n") + context
        body = {"model": GEMINI_MODEL, "store": False,
                "system_instruction": PREVIEW_SYSTEM_INSTRUCTION if preview else SYSTEM_INSTRUCTION,
                "input": [{"type": "text", "text": text}, video],
                "generation_config": {"max_output_tokens": GEMINI_MAX_OUTPUT_TOKENS},
                "response_format": {"type": "text", "mime_type": "application/json",
                                    "schema": PREVIEW_ANALYSIS_SCHEMA if preview else ANALYSIS_SCHEMA}}
        _, payload = http_json("POST", GEMINI_BASE + "/v1beta/interactions", body=body, timeout=GEMINI_TIMEOUT_SECONDS,
                               headers=self._headers({"Api-Revision": GEMINI_API_REVISION}), name="Gemini 분석")
        payload = payload or {}
        texts = [part.get("text", "") for step in payload.get("steps", []) if step.get("type") == "model_output"
                 for part in step.get("content", []) if isinstance(part, dict) and part.get("type") == "text"]
        try:
            result = json.loads("".join(texts))
        except ValueError:
            raise ApiError("Gemini 응답이 JSON이 아닙니다(status %s)" % payload.get("status")) from None
        if not isinstance(result, dict) or not isinstance(result.get("clusters"), list):
            raise ApiError("Gemini 응답에 clusters가 없습니다")
        clusters = rank_clusters(result["clusters"])
        usage = payload.get("usage") or {}
        summary = result.get("summary") if isinstance(result.get("summary"), str) else None
        basis, evidence, preview_end = "video", None, None
        if preview:
            if result.get("basis") not in ("preview", "description"):
                raise ApiError("Gemini 응답의 basis가 preview·description이 아닙니다: %r" % result.get("basis"))
            basis = result["basis"]
            if basis == "preview":
                evidence = clean_text(result.get("preview_evidence"), MAX_CONTEXT_CHARS) or None
                preview_end = clean_text(result.get("preview_end"), 20) or None
        return {"clusters": clusters, "summary": summary, "basis": basis,
                "preview_evidence": evidence, "preview_end": preview_end,
                "input_tokens": usage.get("total_input_tokens") or 0,
                "output_tokens": usage.get("total_output_tokens") or 0,
                "thought_tokens": usage.get("total_thought_tokens") or 0}


# ---------------------------------------------------------------- 영상 하나 처리

def save_thumbnail(run, item, meta):
    """썸네일을 thumbnails/{platform}_{external_id}.{확장자}로 받는다. 받지 못하면 None(경고만 남긴다)"""
    url = meta.get("thumbnail_url")
    if not url:
        run.add_warning(item, "썸네일 주소가 없습니다")
        return None
    partial = run.thumbnails / ("%s_%s.download" % (item["platform"], item["externalId"]))
    try:
        download(url, partial, MAX_THUMBNAIL_BYTES, meta.get("video_headers"))
        extension = image_extension(partial)
        if extension is None:
            raise ApiError("이미지가 아닙니다")
        target = run.thumbnails / ("%s_%s.%s" % (item["platform"], item["externalId"], extension))
        partial.replace(target)
        return target.name
    except ApiError as e:
        run.add_warning(item, "썸네일을 받지 못했습니다: %s" % e)
        return None
    finally:
        partial.unlink(missing_ok=True)


def context_of(item, meta):
    """Gemini에 참고로 넘기는 게시물 제목·글"""
    parts = []
    if item["platform"] == "youtube" and meta.get("title"):
        parts.append(meta["title"])
    for text in (meta.get("caption"), item.get("title"), item.get("description")):
        text = clean_text(text, MAX_CONTEXT_CHARS)
        if text and text not in parts:
            parts.append(text)
            break
    return "\n".join(parts)[:MAX_CONTEXT_CHARS]


def analyze(run, gemini, item, meta, video_path, video_format):
    """Gemini로 분석한다. 보관한 결과가 있으면 그것을 쓴다.
    PREVIEW_MIN_SECONDS를 넘는 영상은 앞 PREVIEW_WINDOW_SECONDS초만 넘겨 미리보기 구간(없으면 제목·글)으로 판단한다.
    길이를 모르면 영상 전체를 넘긴다"""
    cached = run.cached_analysis(item)
    if cached is not None:
        run.count("gemini", "from_cache")
        run.remember_clusters(cluster_names(cached["clusters"]))
        return {**cached, "from_cache": True}
    duration = meta.get("duration")
    preview = duration is not None and duration > PREVIEW_MIN_SECONDS
    video = {"type": "video"}
    uploaded = None
    try:
        if item["platform"] == "youtube":
            video["uri"] = "https://www.youtube.com/watch?v=" + item["externalId"]
        else:
            uploaded = gemini.upload(video_path)
            video["uri"] = uploaded["uri"]
            video["mime_type"] = uploaded.get("mimeType") or "video/mp4"
        if video_format == "LONG":
            video["resolution"] = "low"
        if preview:
            video["processing"] = {"type": "static", "start_offset": "0s",
                                   "end_offset": "%ds" % PREVIEW_WINDOW_SECONDS}
        result = gemini.analyze(video, context_of(item, meta), run.prompt_clusters(), preview)
    except ApiError as e:
        run.count("gemini", "failed")
        raise ItemError("analysis", e) from None
    finally:
        if uploaded is not None:
            gemini.delete(uploaded)
    clusters = result["clusters"]
    if not clusters:
        run.count("gemini", "failed")
        raise ItemError("analysis", "Gemini가 요소를 뽑지 못했습니다")
    run.remember_clusters(cluster_names(clusters))
    run.count("gemini", "analyzed")
    run.count("gemini", "input_tokens", result["input_tokens"])
    run.count("gemini", "output_tokens", result["output_tokens"])
    run.count("gemini", "thought_tokens", result["thought_tokens"])
    if preview:
        run.count("gemini", "preview_found" if result["basis"] == "preview" else "preview_missing")
    if duration:
        # Gemini에 넘긴 길이. 긴 영상은 앞부분만 넘긴다
        run.count("gemini", "video_seconds", int(round(min(duration, PREVIEW_WINDOW_SECONDS) if preview else duration)))
    entry = {"clusters": clusters, "summary": result["summary"], "basis": result["basis"],
             "preview_evidence": result["preview_evidence"], "preview_end": result["preview_end"], "model": GEMINI_MODEL,
             "analyzed_at": now_kst().replace(tzinfo=None).isoformat(timespec="seconds"),
             "input_tokens": result["input_tokens"], "output_tokens": result["output_tokens"],
             "thought_tokens": result["thought_tokens"],
             "width": meta.get("width"), "height": meta.get("height"), "duration": duration}
    run.save_analysis(item, entry)
    return entry


def process(run, gemini, item, meta):
    """영상 하나: 썸네일 → (YouTube가 아니면) 영상 받기 → 형식 → 분석 → feed.csv 줄"""
    video_path = None
    try:
        if STOP.is_set():
            return
        thumbnail = save_thumbnail(run, item, meta)
        cached = run.cached_analysis(item)
        if cached is not None:
            for field in ("width", "height", "duration"):
                if meta.get(field) is None and cached.get(field) is not None:
                    meta[field] = cached[field]
        elif item["platform"] != "youtube":
            video_path = run.videos / ("%s_%s.mp4" % (item["platform"], item["externalId"]))
            try:
                download(meta["video_url"], video_path, MAX_VIDEO_BYTES, meta.get("video_headers"))
            except ApiError as e:
                raise ItemError("download", "영상을 받지 못했습니다: %s" % e) from None
            duration, width, height = mp4_info(video_path)
            if meta.get("duration") is None and duration is not None:
                meta["duration"] = duration
            if (not meta.get("width") or not meta.get("height")) and width and height:
                meta["width"], meta["height"] = width, height
        video_format = decide_format(meta)
        analysis = analyze(run, gemini, item, meta, video_path, video_format)
        title = (meta.get("title") or first_line(item.get("title")) or first_line(item.get("description"))
                 or "%s 영상 %s" % (PLATFORM_LABELS[item["platform"]], item["externalId"]))
        row = {
            "platform": item["platform"],
            "external_id": item["externalId"],
            "format": video_format,
            "title": clean_text(title, 255),
            "profile_name": clean_text(meta.get("profile_name"), 100) or "",
            "thumbnail_file": thumbnail or "",
            "source_url": item["url"],
            "duration_seconds": "" if meta.get("duration") is None else int(round(meta["duration"])),
            "clusters": json.dumps(analysis["clusters"], ensure_ascii=False),
            "view_count": "" if meta.get("view_count") is None else meta["view_count"],
            "published_at": meta.get("published_at") or local_time(item.get("publishedAt")) or "",
        }
        if not thumbnail:
            with run.lock:
                run.stats["thumbnail_missing"] += 1
        run.add_row(item, row, analysis)
    except ItemError as e:
        run.add_error(item, e.stage, e.reason)
    except Exception as e:  # 한 영상의 예상하지 못한 오류로 전체를 멈추지 않는다
        run.add_error(item, "unexpected", repr(e))
    finally:
        if video_path is not None:
            video_path.unlink(missing_ok=True)
            video_path.with_name(video_path.name + ".part").unlink(missing_ok=True)
        run.finish_item()


# ---------------------------------------------------------------- 파일 쓰기

def write_json(path, value):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(value, f, ensure_ascii=False, indent=1)


def write_metadata(run, metadata):
    with open(run.folder / "metadata.csv", "w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=METADATA_COLUMNS)
        writer.writeheader()
        for item in run.items:
            meta = metadata.get(cache_key(item))
            ok = isinstance(meta, dict)
            writer.writerow({
                "platform": item["platform"], "external_id": item["externalId"], "url": item["url"],
                "title": item.get("title") or "", "description": item.get("description") or "",
                "published_at": item.get("publishedAt") or "",
                "video_file": "videos/%s_%s.mp4" % (item["platform"], item["externalId"])
                if ok and item["platform"] != "youtube" else "",
                "platform_title": (meta.get("title") or "") if ok else "",
                "profile_name": (meta.get("profile_name") or "") if ok else "",
                "duration_seconds": "" if not ok or meta.get("duration") is None else int(round(meta["duration"])),
                "width": (meta.get("width") or "") if ok else "",
                "height": (meta.get("height") or "") if ok else "",
                "view_count": "" if not ok or meta.get("view_count") is None else meta["view_count"],
                "platform_published_at": (meta.get("published_at") or "") if ok else "",
                "metadata_error": "" if ok else str(meta.reason if isinstance(meta, ItemError) else "정보 없음"),
            })


def write_results(run):
    rows = [run.rows[cache_key(item)] for item in run.items if cache_key(item) in run.rows]
    with open(run.folder / "feed.csv", "w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=FEED_COLUMNS)
        writer.writeheader()
        writer.writerows(rows)
    order = {cache_key(item): index for index, item in enumerate(run.items)}
    run.analyses.sort(key=lambda a: order.get("%s:%s" % (a["platform"], a["external_id"]), 0))
    write_json(run.folder / "analysis.json", run.analyses)
    write_json(run.folder / "errors.json", run.errors)
    by_platform = {}
    for platform in PLATFORMS:
        links = sum(1 for item in run.items if item["platform"] == platform)
        if links:
            by_platform[platform] = {
                "links": links,
                "rows": sum(1 for row in rows if row["platform"] == platform),
                "errors": sum(1 for error in run.errors if error["platform"] == platform),
            }
    finished = now_kst()
    write_json(run.folder / "summary.json", {
        "folder": run.folder.name,
        "model": GEMINI_MODEL,
        "started_at": run.started.replace(tzinfo=None).isoformat(timespec="seconds"),
        "finished_at": finished.replace(tzinfo=None).isoformat(timespec="seconds"),
        "elapsed_seconds": int((finished - run.started).total_seconds()),
        "links": run.total,
        "rows": len(rows),
        "errors": len(run.errors),
        "formats": {fmt: sum(1 for row in rows if row["format"] == fmt) for fmt in ("SHORT", "LONG")},
        "by_platform": by_platform,
        "errors_by_stage": {stage: sum(1 for e in run.errors if e["stage"] == stage)
                            for stage in sorted({e["stage"] for e in run.errors})},
        "new_clusters": len(run.new_clusters),
        **run.stats,
        "warnings": run.warnings,
    })
    return rows


# ---------------------------------------------------------------- 입력과 실행

def read_input():
    try:
        payload = json.loads(sys.stdin.buffer.read() or b"null")
    except ValueError as e:
        log("입력이 JSON이 아닙니다: %s" % e)
        return None
    if not isinstance(payload, dict) or not isinstance(payload.get("links"), list):
        log('입력 형식이 아닙니다. 예: {"links": [{"platform": "youtube", "externalId": "...", "url": "..."}], "clusters": []}')
        return None
    links, seen = [], set()
    for link in payload["links"]:
        if not isinstance(link, dict) or link.get("platform") not in PLATFORMS \
                or not isinstance(link.get("externalId"), str) or not EXTERNAL_ID.match(link["externalId"]) \
                or not isinstance(link.get("url"), str):
            log("형식이 틀린 링크를 건너뜀: %s" % json.dumps(link, ensure_ascii=False)[:200])
            continue
        if cache_key(link) in seen:
            continue
        seen.add(cache_key(link))
        links.append(link)
    clusters = payload.get("clusters") if isinstance(payload.get("clusters"), list) else []
    return links, [c for c in clusters if isinstance(c, str)]


def main():
    signal.signal(signal.SIGTERM, on_terminate)
    gemini_key = os.environ.get(GEMINI_KEY_ENV, "").strip()
    if not gemini_key:
        log("환경 변수 %s가 없습니다" % GEMINI_KEY_ENV)
        return 2
    parsed = read_input()
    if parsed is None:
        return 2
    links, clusters = parsed
    keys = {"sources": os.environ.get(SOURCES_KEY_ENV, "").strip(),
            "youtube": os.environ.get(YOUTUBE_KEY_ENV, "").strip(),
            "x": os.environ.get(X_TOKEN_ENV, "").strip()}
    try:
        run = Run(links, clusters)
    except OSError as e:
        log("결과 폴더를 만들지 못했습니다(%s): %s" % (CACHE_DIR, e))
        return 1
    write_json(run.folder / "links.json", {"links": links, "clusters": clusters})
    log("피드 수집 시작: %s, 영상 %d건(%s), 기존 클러스터 %d개" % (
        run.folder.name, len(links),
        ", ".join("%s %d" % (p, sum(1 for i in links if i["platform"] == p)) for p in PLATFORMS),
        len(run.backend_clusters)))

    metadata = collect_metadata(run, keys) if links else {}
    write_metadata(run, metadata)
    ready = []
    for item in links:
        meta = metadata.get(cache_key(item))
        if isinstance(meta, dict):
            ready.append((item, meta))
        else:
            error = meta if isinstance(meta, ItemError) else ItemError("metadata", "영상 정보를 받지 못했습니다")
            run.add_error(item, error.stage, error.reason)
            run.finish_item()
    log("영상 정보: %d건 중 %d건 받음. 분석을 시작합니다(동시 %d건)" % (len(links), len(ready), WORKERS))
    log("ready %d/%d" % (len(ready), len(links)))

    gemini = Gemini(gemini_key)
    executor = concurrent.futures.ThreadPoolExecutor(max_workers=WORKERS, thread_name_prefix="feed")
    try:
        futures = [executor.submit(process, run, gemini, item, meta) for item, meta in ready]
        for future in concurrent.futures.as_completed(futures):
            future.result()
    except BaseException:
        # 종료 신호: 남은 영상은 시작하지 않고, 처리 중인 영상은 기다리지 않는다(stop_now)
        STOP.set()
        executor.shutdown(wait=False, cancel_futures=True)
        raise
    executor.shutdown(wait=True)

    rows = write_results(run)
    gemini_stats = run.stats["gemini"]
    log("피드 수집 끝: %s, feed.csv %d줄, 처리하지 못한 영상 %d건, Gemini 분석 %d건(보관 결과 %d건, 긴 영상 미리보기 있음 %d·없음 %d), "
        "토큰 입력 %d·출력 %d·생각 %d" % (
            run.folder.name, len(rows), len(run.errors), gemini_stats["analyzed"], gemini_stats["from_cache"],
            gemini_stats["preview_found"], gemini_stats["preview_missing"], gemini_stats["input_tokens"],
            gemini_stats["output_tokens"], gemini_stats["thought_tokens"]))
    sys.stdout.write(json.dumps({"folder": run.folder.name, "rows": len(rows), "errors": len(run.errors)}) + "\n")
    sys.stdout.flush()
    return 0


def stop_now(code, message):
    """작업 스레드를 기다리지 않고 끝낸다. 진행 중인 요청은 버린다(Gemini에 올린 파일은 48시간 뒤 저절로 지워진다)"""
    STOP.set()
    log(message)
    sys.stderr.flush()
    os._exit(code)


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Terminated:
        stop_now(143, "종료 신호를 받아 멈췄습니다")
    except KeyboardInterrupt:
        stop_now(130, "Ctrl+C로 멈췄습니다")
