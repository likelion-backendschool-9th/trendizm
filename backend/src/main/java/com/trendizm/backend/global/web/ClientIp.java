package com.trendizm.backend.global.web;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * 사용자 IP. 운영에서는 nginx가 접속한 IP로 덮어써 넘기는 X-Real-IP 헤더로 받는다(브라우저가 바꿀 수 없다).
 * Next(BFF)는 이 값을 백엔드에 그대로 넘긴다(app/api의 catch-all, 서버 컴포넌트의 serverFetch).
 * IP별 제한(메일 요청)과 IP별 집계(인기 검색어)가 같은 규칙으로 읽도록 여기 한 곳에 둔다.
 */
public final class ClientIp {

    /** 사용자 IP를 담은 헤더 */
    public static final String HEADER = "X-Real-IP";

    /** 각 칸 0~255인 IPv4. "1.2.3"처럼 칸이 모자란 값은 InetAddress가 다른 주소로 바꿔 읽어서 받지 않는다 */
    private static final Pattern IPV4 =
            Pattern.compile("((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)");

    private ClientIp() {
    }

    /**
     * IP별 제한·집계에 쓸 값. IPv4는 주소 그대로, IPv6는 앞 64비트(/64 대역)다. IPv6는 한 사람이 /64 안에서 주소를 쉽게 바꿀 수 있어서다.
     * IPv4가 들어간 IPv6(::ffff:a.b.c.d)는 IPv4로 본다. 비었거나 IP가 아니면 null이다.
     * 이름을 DNS로 찾지 않게, InetAddress에는 IP 글자만 넘긴다:
     * IPv4는 점 네 칸(각 0~255)만, IPv6는 콜론이 있는 값만(콜론이 있으면 InetAddress가 IPv6 글자로만 읽고 이름으로 찾지 않는다).
     * proxy가 넘긴 값만 오지만(백엔드는 바깥에 열려 있지 않다), 로컬 실행에서는 브라우저가 보낸 값이 그대로 온다
     */
    public static String normalize(String clientIp) {
        if (clientIp == null) {
            return null;
        }
        String ip = clientIp.strip();
        if (ip.isEmpty() || ip.length() > 45) {
            return null;
        }
        if (ip.indexOf(':') < 0) {
            return IPV4.matcher(ip).matches() ? ip : null;
        }
        if (!ip.matches("[0-9A-Fa-f.:]+")) {
            return null;
        }
        try {
            InetAddress address = InetAddress.getByName(ip);
            if (address instanceof Inet6Address) {
                return HexFormat.of().formatHex(address.getAddress(), 0, 8) + "::/64";
            }
            return address.getHostAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }
}
