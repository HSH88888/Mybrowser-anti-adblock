package com.hsh.mybrowser;

/**
 * 말로 이동·명령(VoiceCommand.Pure) 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 *
 * 확인하는 것: 명령 알아듣기(command — 조사·공손한 꼬리 떼기 포함), 사이트 이름만 남기기(siteQuery),
 *             메일 사전(네이버 메일·지메일·다음 메일), 확인 문구(로/으로·을/를),
 *             1.0.95 — 사이트 지정 검색(siteSearch)·지금 사이트에서 검색(currentSiteSearch)·입력(fill)·
 *             검색 주소(SearchUrls.Pure.SITE_URLS)·JS 문자열(jsQuote).
 */
public class VoiceCommandCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static void ok(String name, boolean good, String detail) {
        if (good) pass++;
        else fail++;
        System.out.println((good ? "  PASS " : "  FAIL ") + name + (good ? "" : "  → " + detail));
    }

    static String url(String said) {
        VoiceShortcutAdd.Pure.Site s = VoiceShortcutAdd.Pure.lookup(VoiceCommand.Pure.siteQuery(said));
        return s == null ? null : s.url;
    }

    /** 1.0.95: 사이트 지정 검색 — {사이트, 검색어, 주소} 중 하나 */
    static String sPart(String said, int part) {
        VoiceCommand.Pure.Search s = VoiceCommand.Pure.siteSearch(said);
        if (s == null) return null;
        return part == 0 ? s.site : part == 1 ? s.query : s.url;
    }

    static String sSite(String said) {
        return sPart(said, 0);
    }

    static String sQuery(String said) {
        return sPart(said, 1);
    }

    static String sUrl(String said) {
        return sPart(said, 2);
    }

    /** 1.0.95: 지금 페이지에서 할 일 — 검색어 / 검색인지(submit) */
    static String fQuery(String said) {
        VoiceCommand.Pure.Fill f = VoiceCommand.Pure.fill(said);
        return f == null ? null : f.query;
    }

    static Object fSubmit(String said) {
        VoiceCommand.Pure.Fill f = VoiceCommand.Pure.fill(said);
        return f == null ? null : (Object) f.submit;
    }

    static String here(String pageUrl, String query) {
        VoiceCommand.Pure.Search s = VoiceCommand.Pure.currentSiteSearch(pageUrl, query);
        return s == null ? null : s.url;
    }

    static String host(String pageUrl) {
        return VoiceCommand.Pure.hostOf(pageUrl);
    }

    public static void main(String[] args) {
        System.out.println("말로 이동·명령 (VoiceCommand)");

        // ---- 1) 브라우저 명령: 그대로 / 공손한 꼬리 붙은 말 / 띄어쓰기
        eq("뒤로", VoiceCommand.Pure.BACK, VoiceCommand.Pure.command("뒤로"));
        eq("뒤로 가줘", VoiceCommand.Pure.BACK, VoiceCommand.Pure.command("뒤로 가줘"));
        eq("이전 페이지로", VoiceCommand.Pure.NONE, VoiceCommand.Pure.command("이전 페이지로"));
        eq("앞으로", VoiceCommand.Pure.FORWARD, VoiceCommand.Pure.command("앞으로"));
        eq("홈으로 가줘", VoiceCommand.Pure.HOME, VoiceCommand.Pure.command("홈으로 가줘"));
        eq("새로 고침", VoiceCommand.Pure.RELOAD, VoiceCommand.Pure.command("새로 고침"));
        eq("읽어줘", VoiceCommand.Pure.READ, VoiceCommand.Pure.command("읽어줘"));
        eq("페이지 읽어줘", VoiceCommand.Pure.READ, VoiceCommand.Pure.command("페이지 읽어줘"));
        eq("번역해줘", VoiceCommand.Pure.TRANSLATE, VoiceCommand.Pure.command("번역해줘"));
        eq("AI 질문", VoiceCommand.Pure.ASK, VoiceCommand.Pure.command("AI 질문"));
        eq("자동 스크롤", VoiceCommand.Pure.SCROLL, VoiceCommand.Pure.command("자동 스크롤"));
        eq("더보기", VoiceCommand.Pure.MORE, VoiceCommand.Pure.command("더보기"));
        eq("명령이 아닌 말", VoiceCommand.Pure.NONE, VoiceCommand.Pure.command("구글로 이동"));
        eq("사이트 이름은 명령이 아님 (다음)", VoiceCommand.Pure.NONE, VoiceCommand.Pure.command("다음"));
        eq("빈 말", VoiceCommand.Pure.NONE, VoiceCommand.Pure.command(""));

        // ---- 2) 사이트 이름만 남기기: '~로 이동'·'~ 열어줘' 꼬리 떼기
        eq("구글로 이동", "구글", VoiceCommand.Pure.siteQuery("구글로 이동"));
        eq("구글 (그대로)", "구글", VoiceCommand.Pure.siteQuery("구글"));
        eq("구글로 가줘", "구글", VoiceCommand.Pure.siteQuery("구글로 가줘"));
        eq("다음으로 이동", "다음", VoiceCommand.Pure.siteQuery("다음으로 이동"));
        eq("유튜브 열어줘", "유튜브", VoiceCommand.Pure.siteQuery("유튜브 열어줘"));
        eq("네이버 메일", "네이버 메일", VoiceCommand.Pure.siteQuery("네이버 메일"));
        eq("지메일 열어줘", "지메일", VoiceCommand.Pure.siteQuery("지메일 열어줘"));
        eq("사이트 이름이 없으면 빈 값", "", VoiceCommand.Pure.siteQuery("이동"));

        // ---- 3) 사전 맞추기: 말한 문장 → 주소 (메일 사이트 포함)
        eq("구글로 이동 → google.com", "https://www.google.com", url("구글로 이동"));
        eq("네이버 메일 → mail.naver.com", "https://mail.naver.com", url("네이버 메일"));
        eq("네이버 메일함", "https://mail.naver.com", url("네이버 메일함"));
        eq("구글 메일 → mail.google.com", "https://mail.google.com", url("구글 메일"));
        eq("지메일", "https://mail.google.com", url("지메일 열어줘"));
        eq("gmail", "https://mail.google.com", url("gmail"));
        eq("다음 메일", "https://mail.daum.net", url("다음 메일"));
        eq("유튜브", "https://m.youtube.com", url("유튜브 열어줘"));
        eq("사전에 없는 곳", null, url("경기도청으로 이동"));

        // ---- 4) 확인 문구: 받침에 맞는 조사
        eq("구글로 이동하시겠습니까?", "구글로 이동하시겠습니까?", VoiceCommand.Pure.siteQuestion("구글"));
        eq("다음으로 이동하시겠습니까?", "다음으로 이동하시겠습니까?", VoiceCommand.Pure.siteQuestion("다음"));
        eq("지메일로 이동하시겠습니까?", "지메일로 이동하시겠습니까?", VoiceCommand.Pure.siteQuestion("지메일"));
        eq("경기도청을 검색하시겠습니까?", "경기도청을 검색하시겠습니까?",
                VoiceCommand.Pure.searchQuestion("경기도청"));
        eq("구글을 검색하시겠습니까?", "구글을 검색하시겠습니까?", VoiceCommand.Pure.searchQuestion("구글"));
        eq("네이버를 검색하시겠습니까?", "네이버를 검색하시겠습니까?", VoiceCommand.Pure.searchQuestion("네이버"));

        // ---- 5) 사전 별칭이 겹쳐 엉뚱한 곳으로 가지 않는지 (메일 이름들)
        ok("'메일'은 네이버 메일(기본값)로 묻는다", "https://mail.naver.com".equals(url("메일")), "" + url("메일"));
        ok("'네이버'는 네이버", "https://m.naver.com".equals(url("네이버")), "" + url("네이버"));

        // ---- 6) 사이트 지정 검색: "유튜브에 아이유 검색해 줘" (1.0.95)
        eq("유튜브에 아이유 검색해 줘 → 사이트", "유튜브", sSite("유튜브에 아이유 검색해 줘"));
        eq("유튜브에 아이유 검색해 줘 → 검색어", "아이유", sQuery("유튜브에 아이유 검색해 줘"));
        eq("유튜브에 아이유 검색해 줘 → 주소", "https://m.youtube.com/results?search_query=%EC%95%84%EC%9D%B4%EC%9C%A0",
                sUrl("유튜브에 아이유 검색해 줘"));
        eq("쿠팡에서 생수 찾아줘", "생수", sQuery("쿠팡에서 생수 찾아줘"));
        ok("쿠팡에서 생수 찾아줘 → 모바일 쿠팡 검색",
                ("https://m.coupang.com/nm/search?q=" + "%EC%83%9D%EC%88%98").equals(sUrl("쿠팡에서 생수 찾아줘")),
                "" + sUrl("쿠팡에서 생수 찾아줘"));
        eq("네이버에 동탄 날씨 검색", "네이버", sSite("네이버에 동탄 날씨 검색"));
        eq("네이버에 동탄 날씨 검색 → 검색어(띄어쓰기 유지)", "동탄 날씨", sQuery("네이버에 동탄 날씨 검색"));
        ok("네이버에 동탄 날씨 검색 → 네이버 검색 주소",
                ("https://m.search.naver.com/search.naver?query=%EB%8F%99%ED%83%84%20%EB%82%A0%EC%94%A8")
                        .equals(sUrl("네이버에 동탄 날씨 검색")), "" + sUrl("네이버에 동탄 날씨 검색"));
        eq("구글에 강아지 검색해줘", "구글", sSite("구글에 강아지 검색해줘"));
        ok("구글 검색 주소", ("https://www.google.com/search?q=%EA%B0%95%EC%95%84%EC%A7%80")
                .equals(sUrl("구글에 강아지 검색해줘")), "" + sUrl("구글에 강아지 검색해줘"));
        eq("다음에서 환율 검색", "다음", sSite("다음에서 환율 검색"));
        eq("나무위키에서 방탄소년단 찾아줘", "나무위키", sSite("나무위키에서 방탄소년단 찾아줘"));
        eq("나무위키 검색어", "방탄소년단", sQuery("나무위키에서 방탄소년단 찾아줘"));
        eq("네이버 지도에서 강남역 찾아줘 → 사이트(긴 이름 먼저)", "네이버 지도", sSite("네이버 지도에서 강남역 찾아줘"));
        ok("네이버 지도 검색 주소", ("https://m.map.naver.com/search2/search.naver?query=%EA%B0%95%EB%82%A8%EC%97%AD")
                .equals(sUrl("네이버 지도에서 강남역 찾아줘")), "" + sUrl("네이버 지도에서 강남역 찾아줘"));
        eq("유튜브 뮤직에서 아이유 검색", "유튜브 뮤직", sSite("유튜브 뮤직에서 아이유 검색"));
        ok("유튜브 뮤직 검색 주소", ("https://music.youtube.com/search?q=%EC%95%84%EC%9D%B4%EC%9C%A0")
                .equals(sUrl("유튜브 뮤직에서 아이유 검색")), "" + sUrl("유튜브 뮤직에서 아이유 검색"));
        eq("쿠팡으로 생수 검색", "생수", sQuery("쿠팡으로 생수 검색"));
        eq("유튜브에서 아이유 틀어줘", "아이유", sQuery("유튜브에서 아이유 틀어줘"));
        eq("검색어 끝의 '을'은 뗀다", "아이유", sQuery("유튜브에서 아이유를 검색해 줘"));

        // ---- 6-1) 1.0.130 회귀: 검색어가 다른 사이트 이름이어도 사이트 지정 검색 (사용자 제보)
        //   예전에는 뒤쪽 검색어에 isOnlySite를 걸어 "유튜브에서 넷플릭스 검색해 줘"가 사이트 검색이 아니게 되고,
        //   지금 사이트(유튜브)에서 '유튜브에서 넷플릭스'를 검색하는 확인 창이 떴다.
        eq("유튜브에서 넷플릭스 검색해 줘 → 사이트", "유튜브", sSite("유튜브에서 넷플릭스 검색해 줘"));
        eq("유튜브에서 넷플릭스 검색해 줘 → 검색어", "넷플릭스", sQuery("유튜브에서 넷플릭스 검색해 줘"));
        ok("유튜브에서 넷플릭스 검색해 줘 → 유튜브 검색 주소(넷플릭스)",
                ("https://m.youtube.com/results?search_query=" + "%EB%84%B7%ED%94%8C%EB%A6%AD%EC%8A%A4")
                        .equals(sUrl("유튜브에서 넷플릭스 검색해 줘")), "" + sUrl("유튜브에서 넷플릭스 검색해 줘"));
        eq("네이버에서 다음 검색해 줘 → 사이트", "네이버", sSite("네이버에서 다음 검색해 줘"));
        eq("네이버에서 다음 검색해 줘 → 검색어", "다음", sQuery("네이버에서 다음 검색해 줘"));
        eq("쿠팡에서 유튜브 검색해 줘 → 검색어", "유튜브", sQuery("쿠팡에서 유튜브 검색해 줘"));

        // 사이트 지정 검색이 아닌 것 — 사이트 이동·일반 검색으로 가야 함
        eq("사이트 이름 없는 '아이유 검색해 줘'는 사이트 검색 아님", null, sSite("아이유 검색해 줘"));
        eq("'여기에서 아이유 검색해 줘'는 사이트 검색 아님", null, sSite("여기에서 아이유 검색해 줘"));
        eq("'구글로 이동'은 사이트 검색 아님", null, sSite("구글로 이동"));
        eq("'유튜브에서 검색해 줘'는 검색어가 없어 사이트 검색 아님", null, sSite("유튜브에서 검색해 줘"));
        eq("'다음 주 날씨 검색해 줘'는 '다음' 사이트가 아니다 (조사 없음)", null, sSite("다음 주 날씨 검색해 줘"));
        eq("'넷플릭스에서 뭐 찾아줘'는 검색 주소를 모르니 사이트 검색 아님", null, sSite("넷플릭스에서 뭐 찾아줘"));

        // ---- 7) 지금 페이지에서 검색·입력 (1.0.95)
        eq("'아이유 검색해 줘' → 검색어", "아이유", fQuery("아이유 검색해 줘"));
        eq("'아이유 검색해 줘' → 검색(제출)까지", Boolean.TRUE, fSubmit("아이유 검색해 줘"));
        eq("'여기에서 아이유 검색해 줘' → 검색어", "아이유", fQuery("여기에서 아이유 검색해 줘"));
        eq("'검색어 홍길동 입력해 줘' → 검색어", "홍길동", fQuery("검색어 홍길동 입력해 줘"));
        eq("'검색어 홍길동 입력해 줘' → 입력만", Boolean.FALSE, fSubmit("검색어 홍길동 입력해 줘"));
        eq("'여기에 아이유 입력해 줘' → 검색어", "아이유", fQuery("여기에 아이유 입력해 줘"));
        eq("'안녕하세요 입력해 줘' → 인사말을 망치지 않는다", "안녕하세요", fQuery("안녕하세요 입력해 줘"));
        eq("'홍길동 쳐줘' → 입력만", Boolean.FALSE, fSubmit("홍길동 쳐줘"));
        eq("'아이유 쳐줘' → 검색어", "아이유", fQuery("아이유 쳐줘"));
        eq("'번역해 줘'는 입력·검색 아님 (명령)", null, fQuery("번역해 줘"));
        eq("'구글로 이동'은 입력·검색 아님", null, fQuery("구글로 이동"));
        eq("'검색해 줘'만 말하면 검색어 없음", null, fQuery("검색해 줘"));
        eq("'네이버에서 검색해 줘'는 검색어가 없다 (사이트 이름뿐)", null, fQuery("네이버에서 검색해 줘"));

        // ---- 8) 지금 보고 있는 사이트에서 검색 (1.0.95)
        eq("유튜브를 보고 있으면 유튜브 검색", "https://m.youtube.com/results?search_query=%EC%95%84%EC%9D%B4%EC%9C%A0",
                here("https://m.youtube.com/watch?v=abc", "아이유"));
        eq("쿠팡을 보고 있으면 쿠팡 검색", "https://m.coupang.com/nm/search?q=%EC%83%9D%EC%88%98",
                here("https://www.coupang.com/vp/products/1", "생수"));
        eq("네이버 지도를 보고 있으면 지도 검색",
                "https://m.map.naver.com/search2/search.naver?query=%EA%B0%95%EB%82%A8%EC%97%AD",
                here("https://m.map.naver.com/", "강남역"));
        eq("네이버를 보고 있으면 네이버 검색",
                "https://m.search.naver.com/search.naver?query=%EB%82%A0%EC%94%A8",
                here("https://m.search.naver.com/search.naver?query=x", "날씨"));
        eq("나무위키를 보고 있으면 나무위키 검색", "https://namu.wiki/Search?q=%EC%95%84%EC%9D%B4%EC%9C%A0",
                here("https://namu.wiki/w/아이유", "아이유"));
        eq("지원하지 않는 사이트는 null (페이지 검색창으로)", null, here("https://velog.io/@x", "자바"));
        eq("홈 화면은 null", null, here("file:///android_asset/home.html", "자바"));
        eq("주소가 비면 null", null, here("", "자바"));
        eq("www.는 떼고 본다", "youtube.com", host("https://www.youtube.com/results?q=x"));
        eq("포트가 붙어도 호스트만", "m.youtube.com", host("https://m.youtube.com:443/watch?v=1"));

        // ---- 9) 확인 문구·JS 문자열 (1.0.95)
        eq("유튜브에서 '아이유' 검색할까요?", "유튜브에서 '아이유' 검색할까요?",
                VoiceCommand.Pure.siteSearchAsk("유튜브", "아이유"));
        eq("현재 화면에 '아이유' 입력할까요?", "현재 화면에 '아이유' 입력할까요?",
                VoiceCommand.Pure.fillAsk("아이유"));
        eq("현재 화면에서 '아이유' 검색할까요?", "현재 화면에서 '아이유' 검색할까요?",
                VoiceCommand.Pure.fillSearchAsk("아이유"));
        eq("jsQuote 보통", "'아이유'", VoiceCommand.Pure.jsQuote("아이유"));
        eq("jsQuote 따옴표", "'it\\'s'", VoiceCommand.Pure.jsQuote("it's"));
        eq("jsQuote 역슬래시", "'a\\\\b'", VoiceCommand.Pure.jsQuote("a\\b"));
        eq("jsQuote 줄바꿈", "'a\\nb'", VoiceCommand.Pure.jsQuote("a\nb"));
        eq("jsQuote 꺾쇠(</script> 방지)", "'\\u003c/script\\u003e'", VoiceCommand.Pure.jsQuote("</script>"));
        eq("jsQuote null", "''", VoiceCommand.Pure.jsQuote(null));

        // ---- 10) 검색 사전 점검: 이름은 말로 이동 사전(SITES)과 같아야 하고, 주소는 https
        int bad = 0;
        StringBuilder badName = new StringBuilder();
        for (String[] row : SearchUrls.Pure.SITE_URLS) {
            boolean found = false;
            for (String[] site : VoiceShortcutAdd.Pure.SITES) if (site[0].equals(row[0])) found = true;
            if (!found) {
                bad++;
                badName.append(row[0]).append(' ');
            }
            if (!row[1].startsWith("https://")) bad++;
        }
        ok("검색 사전 이름은 SITES에 있는 이름과 같다 (말로 이동도 같이 됨)", bad == 0, badName.toString());
        ok("검색 주소는 https + 검색어가 들어갈 자리로 끝난다",
                SearchUrls.Pure.SITE_URLS.length >= 7
                        && SearchUrls.Pure.SITE_URLS[0][1].endsWith("search_query=")
                        && SearchUrls.Pure.siteSearch("없는사이트", "x").isEmpty(),
                "" + SearchUrls.Pure.SITE_URLS.length);

        // ---- 11) 긴 자연어 문장 파싱 (Antigravity 개선)
        VoiceCommand.Pure.Search lg1 = VoiceCommand.Pure.siteSearch("유튜브에서 아일릿이란 말을 검색해 주세요");
        eq("긴 인용 꼬리('이란 말을') → 아일릿", "유튜브:아일릿", lg1 == null ? null : lg1.site + ":" + lg1.query);
        VoiceCommand.Pure.Search lg2 = VoiceCommand.Pure.siteSearch("유튜브로 이동해서 아일릿 검색해 줘");
        eq("이동 연결어('이동해서') → 아일릿", "유튜브:아일릿", lg2 == null ? null : lg2.site + ":" + lg2.query);
        VoiceCommand.Pure.Search lg3 = VoiceCommand.Pure.siteSearch("저기 유튜브에서 아일릿 검색해 주실래요");
        eq("앞 군더더기+긴 말끝 → 아일릿", "유튜브:아일릿", lg3 == null ? null : lg3.site + ":" + lg3.query);
        VoiceCommand.Pure.Search lg4 = VoiceCommand.Pure.siteSearch("유튜브에서 아일릿이라고 검색 부탁해");
        eq("'이라고' + '부탁해' → 아일릿", "유튜브:아일릿", lg4 == null ? null : lg4.site + ":" + lg4.query);
        VoiceCommand.Pure.Search lg5 = VoiceCommand.Pure.siteSearch("유튜브에서 아일릿 검색해 줄 수 있겠니");
        eq("긴 어미('검색해 줄 수 있겠니') → 아일릿", "유튜브:아일릿", lg5 == null ? null : lg5.site + ":" + lg5.query);
        VoiceCommand.Pure.Search lg6 = VoiceCommand.Pure.siteSearch("유튜브에서 아일릿이란 말을 검색해 주시겠습니까");
        eq("긴 인용+극존칭('검색해 주시겠습니까') → 아일릿", "유튜브:아일릿", lg6 == null ? null : lg6.site + ":" + lg6.query);
        eq("창 목록 음성 명령", VoiceCommand.Pure.TABS, VoiceCommand.Pure.command("창 목록 열어줘"));
        VoiceCommand.Pure.Search ig1 = VoiceCommand.Pure.siteSearch("인스타그램에서 아일릿 검색");
        eq("인스타그램 지정 검색 → 아일릿", "인스타그램:아일릿", ig1 == null ? null : ig1.site + ":" + ig1.query);

        // ---- 12) 회귀: 명사 속 '검색'(검색어·검색창)을 명령 동사로 오인하지 않는다
        //   예전 isPoliteEnding은 24자 이내 + 허용 글자 집합만 봐서 '서울시 검색어'의 '어'를 어미로 인정했고,
        //   before()가 '검색'을 동사로 잘라 "서울시"만 검색했다(실제 제보).
        eq("'서울시 검색어'는 검색 명령이 아니다 (검색어를 잘라 '서울시'로 만들지 않음)",
                null, fQuery("서울시 검색어"));
        eq("'서울시 검색어'는 사이트 지정 검색도 아니다", null, sSite("서울시 검색어"));
        eq("'서울시 검색어 검색해 줘' → 검색어를 온전히 보존", "서울시 검색어", fQuery("서울시 검색어 검색해 줘"));
        ok("'서울시 검색어 검색해 줘' → 검색어 '서울시'가 아니다",
                !"서울시".equals(fQuery("서울시 검색어 검색해 줘")), "" + fQuery("서울시 검색어 검색해 줘"));
        eq("'유튜브에서 서울시 검색어 검색해 줘' → 사이트", "유튜브", sSite("유튜브에서 서울시 검색어 검색해 줘"));
        eq("'유튜브에서 서울시 검색어 검색해 줘' → 검색어 보존", "서울시 검색어",
                sQuery("유튜브에서 서울시 검색어 검색해 줘"));
        eq("'네이버 검색창'은 검색 명령이 아니다", null, fQuery("네이버 검색창"));
        eq("'검색을'은 검색 명령이 아니다", null, fQuery("검색을"));
        eq("'검색어'만 말하면 검색 명령이 아니다", null, fQuery("검색어"));

        // 기존 정상 표현은 그대로 — 어미 목록으로 바꾸면서도 살아 있어야 한다
        eq("'아이유 검색해 줘' → 아이유", "아이유", fQuery("아이유 검색해 줘"));
        eq("'아일릿 검색해 줄 수 있겠니' → 아일릿", "아일릿", fQuery("아일릿 검색해 줄 수 있겠니"));
        eq("'아이유 검색해 주시겠습니까' → 아이유", "아이유", fQuery("아이유 검색해 주시겠습니까"));
        eq("'검색해 주시겠습니까'만 말하면 검색어 없음", null, fQuery("검색해 주시겠습니까"));
        eq("'아일릿 검색해 주실래요' → 아일릿", "아일릿", fQuery("아일릿 검색해 주실래요"));
        eq("'아일릿 검색해 볼래요' → 아일릿", "아일릿", fQuery("아일릿 검색해 볼래요"));
        eq("'아일릿 찾아줘' → 아일릿", "아일릿", fQuery("아일릿 찾아줘"));
        eq("'유튜브에서 아일릿 검색해 줄 수 있겠니' → 사이트", "유튜브",
                sSite("유튜브에서 아일릿 검색해 줄 수 있겠니"));
        eq("'유튜브에서 아일릿 검색해 주시겠습니까' → 검색어", "아일릿",
                sQuery("유튜브에서 아일릿 검색해 주시겠습니까"));

        System.out.println("[다른 사이트] 후보 고르기 (2.0.47)");
        java.util.List<VoiceShortcutAdd.Pure.Site> c = new java.util.ArrayList<>();
        c.add(new VoiceShortcutAdd.Pure.Site("경기테크노파크", "https://www.gtp.or.kr"));
        c.add(new VoiceShortcutAdd.Pure.Site("GTP 다른 곳", "https://gtp.example.com/a"));
        c.add(new VoiceShortcutAdd.Pure.Site("또 다른 곳", "https://m.other.kr"));
        eq("사이트 이름: www. 떼기", "gtp.or.kr", VoiceCommand.Pure.hostKey("https://www.gtp.or.kr/main?x=1"));
        eq("사이트 이름: m. 떼기·대문자", "other.kr", VoiceCommand.Pure.hostKey("HTTPS://M.OTHER.KR"));
        eq("사이트 이름: null → 빈", "", VoiceCommand.Pure.hostKey(null));
        eq("첫 후보 다음은 둘째", 1, VoiceCommand.Pure.nextOther(c, 0, "https://gtp.or.kr"));
        eq("둘째 다음은 셋째", 2, VoiceCommand.Pure.nextOther(c, 1, "https://gtp.example.com"));
        eq("마지막 다음은 없음(-1)", -1, VoiceCommand.Pure.nextOther(c, 2, "https://m.other.kr"));
        eq("지금과 같은 사이트는 건너뜀", 2, VoiceCommand.Pure.nextOther(c, 0, "https://gtp.example.com/b"));
        eq("후보 없음(null) → -1", -1, VoiceCommand.Pure.nextOther(null, 0, "https://a.com"));
        eq("사전 사이트와 같은 후보는 뺀다", 2, VoiceCommand.Pure.withoutHost(c, "https://gtp.or.kr").size());
        eq("빼고 남은 첫 후보", "GTP 다른 곳", VoiceCommand.Pure.withoutHost(c, "http://gtp.or.kr").get(0).name);
        eq("null 목록 → 빈 목록", 0, VoiceCommand.Pure.withoutHost(null, "https://a.com").size());
        VoiceShortcutAdd.Pure.Site g = VoiceShortcutAdd.Pure.lookup("gtp");
        eq("'gtp'는 챗지피티 (2.0.47 사용자 요청)", "https://chatgpt.com", g == null ? null : g.url);
        VoiceShortcutAdd.Pure.Site g2 = VoiceShortcutAdd.Pure.lookup("지티피");
        eq("'지티피'도 챗지피티", "https://chatgpt.com", g2 == null ? null : g2.url);

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
