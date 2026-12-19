package com.skhu.skhucapstone.common.security;

import java.util.List;

// 우리 프론트엔드가 올라가 있는 주소 목록.
// REST API(CORS)와 채팅(WebSocket)이 같은 목록을 쓰도록 한곳에 모아 둔다.
// 따로 관리하면 한쪽만 고치고 다른 쪽을 빠뜨리기 쉽다.
public final class AllowedOrigins {

    public static final List<String> LIST = List.of(
            "http://localhost:5173",
            "https://skhucapstone.duckdns.org",
            "https://www.clubhubb.co.kr",
            "https://clubhubb.co.kr",
            "https://capstone-frontend-tawny.vercel.app"
    );

    private AllowedOrigins() {
    }
}
