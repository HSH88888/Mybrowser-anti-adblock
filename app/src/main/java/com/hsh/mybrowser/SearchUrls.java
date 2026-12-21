package com.hsh.mybrowser;

import java.net.URLEncoder;

/**
 * 검색 주소를 만드는 **한 곳** (1.0.97).
 *
 * <p>1.0.96까지는 같은 검색 주소가 세 곳에 흩어져 있었다:
 * 주소창 검색엔진(`BrowserBars.searchUrl`), 말로 검색의 사이트 검색 주소(`VoiceCommand.Pure.SEARCH_URLS`),
 * 말로 추가의 무료 Daum 검색(`VoiceShortcutAdd.Pure.DAUM_SEARCH`). 주소 문자열은 그대로 두고
 * **만드는 곳만** 여기로 모았다 — 주소를 고치면 세 기능이 함께 바뀐다(한 곳만 고쳐 서로 달라지는 일이 없다).
 *
 * <p>안드로이드 클래스를 쓰지 않는다(`tests/SearchUrlsCheck.java`가 JDK만으로 확인).
 * 검색어 인코딩은 예전 동작 그대로 두 갈래다:
 * <ul>
 *   <li>{@link Pure#formEnc} — 공백을 `%20`으로. 말로 검색이 사이트 검색 주소에 넣을 때(1.0.95 그대로)</li>
 *   <li>{@link Pure#queryEnc} — 공백을 `+`로. 주소창 검색·Daum 무료 검색(그 이전부터 그대로)</li>
 * </ul>
 */
final class SearchUrls {
    private SearchUrls() {
    }

    static final class Pure {
        private Pure() {
        }

        // 주소창 검색엔진 (MainActivity.ENGINE_KEYS의 키 이름 google·naver·daum)
        static final String GOOGLE = "https://www.google.com/search?q=";
        static final String NAVER = "https://m.search.naver.com/search.naver?query=";
        static final String DAUM = "https://m.search.daum.net/search?q=";

        /** 말로 추가(VoiceShortcutAdd)가 Daum 검색 결과에서 사이트를 찾을 때 — 결과 묶음 보기(w=tot) 주소 */
        static final String DAUM_FREE = "https://m.search.daum.net/search?w=tot&q=";

        /** 검색을 지원하는 사이트 — {이름(VoiceShortcutAdd.Pure.SITES와 같은 이름), 검색 주소 앞부분} */
        static final String[][] SITE_URLS = {
                {"유튜브", "https://m.youtube.com/results?search_query="},
                {"유튜브 뮤직", "https://music.youtube.com/search?q="},
                {"네이버", NAVER},
                {"네이버 지도", "https://m.map.naver.com/search2/search.naver?query="},
                {"구글", GOOGLE},
                {"다음", DAUM},
                {"쿠팡", "https://m.coupang.com/nm/search?q="},
                {"나무위키", "https://namu.wiki/Search?q="},
                {"카카오맵", "https://map.kakao.com/?q="},
                {"인스타그램", "https://www.instagram.com/explore/search/keyword/?q="},
        };

        /** 주소창 검색 — 고른 검색엔진으로 (모르는 키·빈 값이면 네이버, 예전 그대로) */
        static String byEngine(String engineKey, String q) {
            String enc = queryEnc(q);
            if ("google".equals(engineKey)) return GOOGLE + enc;
            if ("daum".equals(engineKey)) return DAUM + enc;
            return NAVER + enc;
        }

        /** 사이트 이름 → 그 사이트의 검색 주소 (모르는 사이트면 "") */
        static String siteSearch(String site, String q) {
            if (site == null) return "";
            for (String[] row : SITE_URLS) if (row[0].equals(site)) return row[1] + formEnc(q);
            return "";
        }

        /** Daum 모바일 무료 검색 주소 (말로 추가가 결과 HTML을 읽음) */
        static String daumFree(String q) {
            return DAUM_FREE + queryEnc(q);
        }

        /** 검색어를 주소에 넣을 수 있게 — 공백은 `%20` (null은 빈 검색어) */
        static String formEnc(String q) {
            try {
                return URLEncoder.encode(q == null ? "" : q, "UTF-8").replace("+", "%20");
            } catch (Exception e) {
                return q == null ? "" : q;
            }
        }

        /** 검색어를 주소에 넣을 수 있게 — 공백은 `+` (null은 빈 검색어) */
        static String queryEnc(String q) {
            try {
                return URLEncoder.encode(q == null ? "" : q, "UTF-8");
            } catch (Exception e) {
                return q == null ? "" : q;
            }
        }
    }
}
