# frontend(Next, BFF)로 넘기는 공통 설정. proxy.conf의 location 여러 곳에서 include한다.
# 확장자가 .conf가 아니라서 conf.d/*.conf로 따로 읽히지 않는다(include한 곳에서만 쓰인다).

# frontend 주소를 요청 때마다 Docker DNS(127.0.0.11)에서 찾는다(10초 캐시).
# 이름을 proxy_pass에 바로 쓰면 시작할 때 한 번만 찾아서, 배포로 frontend가 다시 만들어져 IP가 바뀌면 502가 난다
resolver 127.0.0.11 valid=10s ipv6=off;
set $frontend http://frontend:3000;
proxy_pass $frontend;
proxy_http_version 1.1;
# 서버 nginx가 넘긴 Host를 그대로 넘긴다. BFF가 쓰기 요청의 출처를 Host로 확인한다(frontend/lib/api/bff.ts isCrossSiteWrite).
# X-Forwarded-* 같은 나머지 요청 헤더는 nginx가 그대로 넘긴다
proxy_set_header Host $http_host;
# 사용자 IP. proxy.conf의 real_ip 설정으로 $remote_addr는 서버 nginx가 넘긴 사용자 IP다. 받은 헤더를 그대로 넘기지 않고
# 이 값으로 다시 써서, 서버 nginx 설정이 바뀌어도 사용자가 꾸민 값이 BFF로 가지 않게 한다.
# BFF(frontend/app/api/[...path]/route.ts)가 백엔드에 넘기고, 백엔드는 메일 요청의 IP별 하루 제한에 쓴다(#163)
proxy_set_header X-Real-IP $remote_addr;
# nginx는 기본으로 응답의 X-Accel-Buffering을 지운다. SSE(/api/notifications/stream)의 "no"를 이 nginx를 넣기 전처럼
# 서버 nginx까지 넘겨, 서버 nginx가 알림을 모아 두지 않게 한다(이 nginx도 이 헤더를 보고 모아 두지 않는다).
# SSE ping(25초)이 proxy_read_timeout(기본 60초)보다 짧아서 연결이 끊기지 않는다
proxy_pass_header X-Accel-Buffering;
