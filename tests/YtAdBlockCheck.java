package com.hsh.mybrowser;

/**
 * 1.0.3 — 유튜브 자체 광고 경로·ad.js 스텁 판정 확인 (YtAdBlock, 안드로이드 없이 돈다).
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

        // ---- 플레이어 광고 스크립트 ad.js → 빈 JS 스텁
        eq("m.youtube.com /s/player/.../ad.js → 스텁", YtAdBlock.KIND_AD_SCRIPT,
                YtAdBlock.kind("https://m.youtube.com/s/player/e03ac44d/player-plasma-es6-ko_KR.vflset/ad.js"));
        eq("www.youtube.com /s/player/.../ad.js → 스텁", YtAdBlock.KIND_AD_SCRIPT,
                YtAdBlock.kind("https://www.youtube.com/s/player/e03ac44d/player-plasma-es6-ko_KR.vflset/ad.js"));
        eq("ad.js 쿼리·#조각이 붙어도 스텁", true,
                YtAdBlock.isPlayerAdScript("https://m.youtube.com/s/player/aaa/x/ad.js?v=1#f"));
        eq("youtube.com 루트의 /s/player/.../ad.js → 스텁", true,
                YtAdBlock.isPlayerAdScript("https://youtube.com/s/player/aaa/ad.js"));
        eq("ad.js 스텁 내용은 /* blocked */", "/* blocked */", YtAdBlock.STUB_JS);
        eq("ad.js 스텁은 application/javascript 200 OK 로 돌려준다", "application/javascript", YtAdBlock.MIME_JS);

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

        System.out.println(fail == 0 ? "  전부 통과 (" + pass + ")" : "  실패 " + fail + " / 통과 " + pass);
        if (fail > 0) System.exit(1);
    }
}
