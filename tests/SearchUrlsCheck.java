package com.hsh.mybrowser;

/**
 * 검색 주소 만들기(SearchUrls.Pure) 확인 — 안드로이드 없이 돎 (1.0.97).
 *
 * 옛 세 곳(BrowserBars.searchUrl · VoiceCommand.Pure.SEARCH_URLS · VoiceShortcutAdd.Pure.DAUM_SEARCH)의
 * 주소 문자열과 **한 글자도 다르지 않은지**를 못 박는다 — 통합하면서 주소가 바뀌면 여기서 걸린다.
 * 실행: bash tools/check_compile.sh
 */
public class SearchUrlsCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static void ok(String name, boolean cond, String detail) {
        if (cond) pass++;
        else fail++;
        System.out.println((cond ? "  PASS " : "  FAIL ") + name + (cond ? "" : "  → " + detail));
    }

    public static void main(String[] args) {
        System.out.println("검색 주소 한 곳 (1.0.97 · SearchUrls)");

        // ---- 1) 주소창 검색엔진: 1.0.96까지 BrowserBars.searchUrl이 만들던 주소 그대로
        eq("엔진 google", "https://www.google.com/search?q=%EA%B2%BD%EA%B8%B0",
                SearchUrls.Pure.byEngine("google", "경기"));
        eq("엔진 daum", "https://m.search.daum.net/search?q=%EA%B2%BD%EA%B8%B0",
                SearchUrls.Pure.byEngine("daum", "경기"));
        eq("엔진 naver", "https://m.search.naver.com/search.naver?query=%EA%B2%BD%EA%B8%B0",
                SearchUrls.Pure.byEngine("naver", "경기"));
        eq("모르는 엔진 키는 naver (예전 default)",
                "https://m.search.naver.com/search.naver?query=x", SearchUrls.Pure.byEngine("없음", "x"));
        eq("빈 엔진 키도 naver", "https://m.search.naver.com/search.naver?query=x",
                SearchUrls.Pure.byEngine("", "x"));
        eq("주소창 검색은 공백을 +로 (예전 그대로)",
                "https://www.google.com/search?q=%EB%84%A4%EC%9D%B4%EB%B2%84+%EC%A7%80%EB%8F%84",
                SearchUrls.Pure.byEngine("google", "네이버 지도"));

        // ---- 2) 사이트 지정 검색: 10곳 (인스타그램 추가)
        eq("사이트 10곳", 10, SearchUrls.Pure.SITE_URLS.length);
        eq("유튜브", "https://m.youtube.com/results?search_query=%EC%95%84%EC%9D%B4%EC%9C%A0",
                SearchUrls.Pure.siteSearch("유튜브", "아이유"));
        eq("유튜브 뮤직", "https://music.youtube.com/search?q=%EC%95%84%EC%9D%B4%EC%9C%A0",
                SearchUrls.Pure.siteSearch("유튜브 뮤직", "아이유"));
        eq("네이버", "https://m.search.naver.com/search.naver?query=%EC%95%84%EC%9D%B4%EC%9C%A0",
                SearchUrls.Pure.siteSearch("네이버", "아이유"));
        eq("네이버 지도", "https://m.map.naver.com/search2/search.naver?query=%EC%95%84%EC%9D%B4%EC%9C%A0",
                SearchUrls.Pure.siteSearch("네이버 지도", "아이유"));
        eq("구글", "https://www.google.com/search?q=%EC%95%84%EC%9D%B4%EC%9C%A0",
                SearchUrls.Pure.siteSearch("구글", "아이유"));
        eq("다음", "https://m.search.daum.net/search?q=%EC%95%84%EC%9D%B4%EC%9C%A0",
                SearchUrls.Pure.siteSearch("다음", "아이유"));
        eq("쿠팡", "https://m.coupang.com/nm/search?q=%EC%83%9D%EC%88%98",
                SearchUrls.Pure.siteSearch("쿠팡", "생수"));
        eq("나무위키", "https://namu.wiki/Search?q=%EC%95%84%EC%9D%B4%EC%9C%A0",
                SearchUrls.Pure.siteSearch("나무위키", "아이유"));
        eq("카카오맵", "https://map.kakao.com/?q=%EC%95%84%EC%9D%B4%EC%9C%A0",
                SearchUrls.Pure.siteSearch("카카오맵", "아이유"));
        eq("인스타그램", "https://www.instagram.com/explore/search/keyword/?q=%EC%95%84%EC%9D%B4%EC%9C%A0",
                SearchUrls.Pure.siteSearch("인스타그램", "아이유"));
        eq("모르는 사이트는 빈 값", "", SearchUrls.Pure.siteSearch("없는사이트", "x"));
        eq("사이트 null은 빈 값", "", SearchUrls.Pure.siteSearch(null, "x"));
        eq("사이트 검색은 공백을 %20으로 (1.0.95 그대로)",
                "https://m.youtube.com/results?search_query=%EC%95%84%EC%9D%B4%EC%9C%A0%20%EB%AE%A4%EC%A7%81",
                SearchUrls.Pure.siteSearch("유튜브", "아이유 뮤직"));
        ok("사이트 이름은 모두 https 주소",
                allHttps(), "https가 아닌 줄이 있음");

        // ---- 3) 말로 추가의 Daum 무료 검색: 1.0.96까지 VoiceShortcutAdd.Pure.DAUM_SEARCH 그대로
        eq("Daum 무료 검색 주소 머리", "https://m.search.daum.net/search?w=tot&q=", SearchUrls.Pure.DAUM_FREE);
        eq("Daum 무료 검색", "https://m.search.daum.net/search?w=tot&q=%EA%B2%BD%EA%B8%B0%EB%8F%84%EC%B2%AD",
                SearchUrls.Pure.daumFree("경기도청"));
        ok("Daum 무료 검색은 띄어쓰기를 +로 (1.0.96 그대로)",
                SearchUrls.Pure.daumFree("네이버 지도").endsWith("+%EC%A7%80%EB%8F%84"),
                SearchUrls.Pure.daumFree("네이버 지도"));
        eq("Daum 무료 검색 null은 빈 검색어", SearchUrls.Pure.DAUM_FREE, SearchUrls.Pure.daumFree(null));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }

    static boolean allHttps() {
        for (String[] row : SearchUrls.Pure.SITE_URLS) if (!row[1].startsWith("https://")) return false;
        return SearchUrls.Pure.GOOGLE.startsWith("https://") && SearchUrls.Pure.NAVER.startsWith("https://")
                && SearchUrls.Pure.DAUM.startsWith("https://");
    }
}
