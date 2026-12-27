package com.hsh.mybrowser;

/**
 * 1.0.3 — 유튜브 자체 광고 경로·ad.js 스텁 판정 확인 (YtAdBlock, 안드로이드 없이 돈다).
 * 1.0.4 — doubleclick 서로게이트(ad_status.js·pagead/id) 200 OK 판정·본문·MIME·헤더와
 *          measurement/follow_on/ 차단 확인.
 * 1.0.8 (2안) — /s/player/.../ad.js 는 더 이상 막지도 빈 스텁으로 바꾸지도 않는다(kind = KIND_NONE,
 *          isPlayerAdScript 는 원본 통과용 판정으로 남김).
 *
 * <p>사용자 로그(2026-12-27)에서 통과하던 유튜브 자체 광고 요청:
 * /api/stats/ads · /ytcs/adview · /ytcs/adinteraction · /pagead/ 와 /s/player/.../ad.js.
 * 정상 재생 API·다른 사이트·호스트가 닮은 주소는 통과해야 한다.
 */
public class YtAdBlockCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("유튜브 자체 광고 경로·ad.js 스텁 판정 (YtAdBlock)");

        // ---- 사용자 로그의 통과 요청 5개 (m.youtube.com / www.youtube.com)
        eq("api/stats/ads → 광고 경로",
                "||youtube.com/api/stats/ads",
                YtAdBlock.matchAdPath("https://m.youtube.com/api/stats/ads?ver&ns&event&device&content_v&el&ei&devicever"));
        eq("ytcs/adview → 광고 경로",
                "||youtube.com/ytcs/adview",
                YtAdBlock.matchAdPath("https://www.youtube.com/ytcs/adview?xi&ytcs_id&ad_cpn&lact"));
        eq("ytcs/adinteraction → 광고 경로",
                "||youtube.com/ytcs/adinteraction",
                YtAdBlock.matchAdPath("https://www.youtube.com/ytcs/adinteraction?xi&ytcs_id&label&ad_mt&acvw&gv"));
        eq("ytcs/adinteraction final → 광고 경로",
                "||youtube.com/ytcs/adinteraction",
                YtAdBlock.matchAdPath("https://www.youtube.com/ytcs/adinteraction?xi&ytcs_id&label&ad_mt&ad_tos&ad_wat&final&ad_cpn"));
        eq("pagead/ → 광고 경로",
                "||youtube.com/pagead/",
                YtAdBlock.matchAdPath("https://www.youtube.com/pagead/1p-user-list/962985656/?x=1"));
        eq("kind(api/stats/ads) = KIND_AD_PATH", YtAdBlock.KIND_AD_PATH,
                YtAdBlock.kind("https://m.youtube.com/api/stats/ads?ver"));

        // ---- 1.0.8 — 플레이어 광고 스크립트 ad.js 는 막지 않고 원본 그대로 통과
        eq("m.youtube.com /s/player/.../ad.js → 차단 종류 아님 (원본 통과)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://m.youtube.com/s/player/e03ac44d/player-plasma-es6-ko_KR.vflset/ad.js"));
        eq("www.youtube.com /s/player/.../ad.js → 차단 종류 아님 (원본 통과)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://www.youtube.com/s/player/e03ac44d/player-plasma-es6-ko_KR.vflset/ad.js"));
        eq("ad.js 판정(isPlayerAdScript)은 통과용으로 남는다", true,
                YtAdBlock.isPlayerAdScript("https://m.youtube.com/s/player/e03ac44d/player-plasma-es6-ko_KR.vflset/ad.js"));
        eq("ad.js 쿼리·#조각이 붙어도 판정", true,
                YtAdBlock.isPlayerAdScript("https://m.youtube.com/s/player/aaa/x/ad.js?v=1#f"));
        eq("youtube.com 루트의 /s/player/.../ad.js → 판정", true,
                YtAdBlock.isPlayerAdScript("https://youtube.com/s/player/aaa/ad.js"));
        eq("ad.js 통과 이유", "통과 · 유튜브 ad.js 원본", YtAdBlock.REASON_AD_SCRIPT_PASS);
        eq("ad_status.js 는 여전히 application/javascript 서로게이트", "application/javascript",
                YtAdBlock.MIME_JS);

        // ---- 같은 호스트의 정상 스크립트·API 는 통과
        eq("플레이어 base.js 는 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://m.youtube.com/s/player/e03ac44d/player-plasma-es6-ko_KR.vflset/base.js"));
        eq("플레이어 captions.js 는 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://m.youtube.com/s/player/e03ac44d/player-plasma-es6-ko_KR.vflset/captions.js"));
        eq("api/stats/watchtime 은 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://m.youtube.com/api/stats/watchtime?ns&el&cpn&ver"));
        eq("api/stats/qoe 는 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://m.youtube.com/api/stats/qoe?fmt&afmt&cpn"));
        eq("api/stats/playback 는 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://m.youtube.com/api/stats/playback?ns&el"));
        eq("youtubei/v1/get_watch 는 아님 (스크럽 스크립트 몫)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://m.youtube.com/youtubei/v1/get_watch?prettyPrint=false"));
        eq("youtubei/v1/next 는 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://m.youtube.com/youtubei/v1/next?prettyPrint=false"));
        eq("페이지 주소 youtube.com/watch 는 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://m.youtube.com/watch?v=vid12345&pp=abc"));
        eq("ytcs/adviewer 는 아님 (경계)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://www.youtube.com/ytcs/adviewer?x=1"));
        eq("pageadx 는 아님 (경계)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://www.youtube.com/pageadx/1"));
        eq("api/stats/adsplus 는 아님 (경계)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://m.youtube.com/api/stats/adsplus"));
        eq("s/player 아닌 /foo/ad.js 는 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://m.youtube.com/foo/ad.js"));

        // ---- 호스트 경계 (하위 도메인만)
        eq("music.youtube.com 도 유튜브 (하위 도메인)", true,
                YtAdBlock.isYoutubeHost("music.youtube.com"));
        eq("대문자·포트·사용자 정보 호스트", "m.youtube.com",
                YtAdBlock.hostOf("https://USER:pw@M.YOUTUBE.COM:443/api/stats/ads?x=1"));
        eq("유튜브가 아닌 호스트 (youtube.com.evil.com)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://youtube.com.evil.com/api/stats/ads"));
        eq("유튜브가 아닌 호스트 (notyoutube.com)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://notyoutube.com/ytcs/adview"));
        eq("다른 사이트 경로에 youtube.com 문자열", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://evil.com/youtube.com/api/stats/ads"));
        eq("다른 사이트의 /s/player/x/ad.js 는 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://example.com/s/player/aaa/ad.js"));
        eq("youtu.be 는 유튜브 페이지 아님", false,
                YtAdBlock.isYoutubePage("https://youtu.be/abc"));
        eq("m.youtube.com/watch 는 유튜브 페이지", true,
                YtAdBlock.isYoutubePage("https://m.youtube.com/watch?v=abc"));
        eq("www.youtube.com 는 유튜브 페이지", true,
                YtAdBlock.isYoutubePage("https://www.youtube.com/"));
        eq("네이버는 유튜브 페이지 아님", false,
                YtAdBlock.isYoutubePage("https://m.naver.com/"));
        eq("null 주소 안전", YtAdBlock.KIND_NONE, YtAdBlock.kind(null));
        eq("빈 주소 안전", YtAdBlock.KIND_NONE, YtAdBlock.kind(""));

        // ---- 1.0.4 — ad_status.js 서로게이트 (200 OK window.google_ad_status = 1;)
        eq("static.doubleclick.net/instream/ad_status.js → 서로게이트", YtAdBlock.KIND_AD_STATUS,
                YtAdBlock.kind("https://static.doubleclick.net/instream/ad_status.js"));
        eq("ad_status.js 쿼리·#조각이 붙어도 서로게이트", true,
                YtAdBlock.isAdStatus("https://static.doubleclick.net/instream/ad_status.js?v=1#f"));
        eq("doubleclick.net 루트 호스트도 ad_status.js 서로게이트", true,
                YtAdBlock.isAdStatus("https://doubleclick.net/instream/ad_status.js"));
        eq("다른 doubleclick 하위 도메인도 ad_status.js 서로게이트", true,
                YtAdBlock.isAdStatus("https://ad.doubleclick.net/instream/ad_status.js"));
        eq("ad_status.js 본문은 window.google_ad_status = 1;", "window.google_ad_status = 1;\n",
                YtAdBlock.AD_STATUS_JS);
        eq("ad_status.js 서로게이트 본문", "window.google_ad_status = 1;\n",
                YtAdBlock.surrogateBody(YtAdBlock.KIND_AD_STATUS));
        eq("ad_status.js 서로게이트 MIME", "application/javascript",
                YtAdBlock.surrogateMime(YtAdBlock.KIND_AD_STATUS));
        eq("ad_status.js 차단 이유", "서로게이트 ad_status.js (200 OK)",
                YtAdBlock.REASON_AD_STATUS);
        eq("ad_status.js: 다른 사이트는 서로게이트 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://example.com/instream/ad_status.js"));
        eq("ad_status.js: doubleclick.net.evil.com 은 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://doubleclick.net.evil.com/instream/ad_status.js"));
        eq("ad_status.js: notdoubleclick.net 은 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://notdoubleclick.net/instream/ad_status.js"));
        eq("ad_status.jsx 는 아님 (경계)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://static.doubleclick.net/instream/ad_status.jsx"));
        eq("/other/ad_status.js 는 아님 (경로 경계)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://static.doubleclick.net/other/ad_status.js"));
        eq("doubleclick 순수 호스트 판정", true, YtAdBlock.isDoubleclickHost("DOUBLECLICK.net"));
        eq("doubleclick 순수 호스트 판정 (evil)", false, YtAdBlock.isDoubleclickHost("doubleclick.net.evil.com"));

        // ---- 1.0.4 — pagead/id 서로게이트 (200 OK {})
        eq("googleads.g.doubleclick.net/pagead/id → 서로게이트", YtAdBlock.KIND_PAGEAD_ID,
                YtAdBlock.kind("https://googleads.g.doubleclick.net/pagead/id"));
        eq("pagead/id 쿼리·#조각이 붙어도 서로게이트", true,
                YtAdBlock.isPageadId("https://googleads.g.doubleclick.net/pagead/id?x=1#f"));
        eq("doubleclick.net 루트의 /pagead/id 도 서로게이트", true,
                YtAdBlock.isPageadId("https://doubleclick.net/pagead/id"));
        eq("pagead/id 본문은 {}", "{}", YtAdBlock.PAGEAD_ID_JSON);
        eq("pagead/id 서로게이트 본문", "{}", YtAdBlock.surrogateBody(YtAdBlock.KIND_PAGEAD_ID));
        eq("pagead/id 서로게이트 MIME", "application/json",
                YtAdBlock.surrogateMime(YtAdBlock.KIND_PAGEAD_ID));
        eq("pagead/id 차단 이유", "서로게이트 pagead/id (200 OK)",
                YtAdBlock.REASON_PAGEAD_ID);
        eq("pagead/id2 는 아님 (경계)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://googleads.g.doubleclick.net/pagead/id2"));
        eq("pagead/ads 는 서로게이트 아님 (adblock-rust 몫)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://googleads.g.doubleclick.net/pagead/ads?client=ca-pub-1"));
        eq("다른 사이트의 /pagead/id 는 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://example.com/pagead/id"));
        eq("pagead/id: doubleclick.net.evil.com 은 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://googleads.g.doubleclick.net.evil.com/pagead/id"));

        // ---- 1.0.4 — 서로게이트 공통: CORS 헤더·MIME·본문(200 OK)
        eq("서로게이트 CORS: Access-Control-Allow-Origin *", "*",
                YtAdBlock.corsHeaders().get("Access-Control-Allow-Origin"));
        eq("서로게이트 캐시 금지: Cache-Control no-store", "no-store",
                YtAdBlock.corsHeaders().get("Cache-Control"));
        eq("ad.js 는 서로게이트하지 않는다 (KIND_NONE MIME 없음)", null, YtAdBlock.surrogateMime(YtAdBlock.KIND_NONE));
        eq("광고 경로는 서로게이트 응답 없음", null, YtAdBlock.surrogateBody(YtAdBlock.KIND_AD_PATH));
        eq("KIND_NONE 은 서로게이트 MIME 없음", null, YtAdBlock.surrogateMime(YtAdBlock.KIND_NONE));

        // ---- 1.0.4 — ||youtube.com/measurement/follow_on/ 차단 (사용자 로그 159번)
        eq("measurement/follow_on/ → 광고 경로",
                "||youtube.com/measurement/follow_on/",
                YtAdBlock.matchAdPath("https://www.youtube.com/measurement/follow_on/962985656/?backend&cname&cver&data&foc_id&label&ptype&random"));
        eq("measurement/follow_on/ → KIND_AD_PATH", YtAdBlock.KIND_AD_PATH,
                YtAdBlock.kind("https://www.youtube.com/measurement/follow_on/962985656/?x=1"));
        eq("measurement/follow_onx 는 아님 (경계)", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://www.youtube.com/measurement/follow_onx/1"));
        eq("다른 사이트의 measurement/follow_on/ 는 아님", YtAdBlock.KIND_NONE,
                YtAdBlock.kind("https://example.com/measurement/follow_on/1"));

        System.out.println(fail == 0 ? "  전부 통과 (" + pass + ")" : "  실패 " + fail + " / 통과 " + pass);
        if (fail > 0) System.exit(1);
    }
}
