package com.hsh.mybrowser;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 말로 바로가기 추가(VoiceShortcutAdd.Pure) 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 *
 * 확인하는 것: 명령어 다듬기(clean) · 사전 맞추기(lookup) · 사전 내용(별칭이 겹치지 않는지) ·
 *             Daum 검색 결과 읽기(parseDaum — tests/fixtures/voice-daum*.html 조각) · 주소 거르기
 */
public class VoiceShortcutCheck {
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
        VoiceShortcutAdd.Pure.Site s = VoiceShortcutAdd.Pure.lookup(said);
        return s == null ? null : s.url;
    }

    static String fixture(String name) {
        String path = "tests/fixtures/" + name;
        try (InputStream in = new FileInputStream(path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (Exception e) {
            System.out.println("  FAIL 조각을 읽지 못함: " + path + " (" + e + ")");
            fail++;
            return "";
        }
    }

    public static void main(String[] args) {
        System.out.println("말로 바로가기 추가 (VoiceShortcutAdd)");

        // ---- 1) 명령어 정리: 말한 문장에서 사이트 이름만
        eq("추가해 줘", "네이버", VoiceShortcutAdd.Pure.clean("네이버 추가해 줘"));
        eq("추가해줘 (붙여서)", "네이버", VoiceShortcutAdd.Pure.clean("네이버 추가해줘"));
        eq("붙여 말한 경우", "네이버", VoiceShortcutAdd.Pure.clean("네이버추가해줘"));
        eq("바로가기 넣어줘", "경기도청", VoiceShortcutAdd.Pure.clean("경기도청 바로가기 넣어줘"));
        eq("사이트 추가", "유튜브", VoiceShortcutAdd.Pure.clean("유튜브 사이트 추가"));
        eq("홈페이지 열어줘", "유튜브", VoiceShortcutAdd.Pure.clean("유튜브 홈페이지 열어줘"));
        eq("사이트 이름에 띄어쓰기", "네이버 지도", VoiceShortcutAdd.Pure.clean("네이버 지도"));
        eq("따옴표·마침표", "넷플릭스", VoiceShortcutAdd.Pure.clean("  \"넷플릭스\" 열어줘. "));
        eq("앞의 군더더기", "네이버", VoiceShortcutAdd.Pure.clean("좀 네이버"));
        eq("군더더기만 말함", "", VoiceShortcutAdd.Pure.clean("추가해줘"));
        eq("빈 말", "", VoiceShortcutAdd.Pure.clean(null));
        eq("주소는 마침표 유지", "naver.com", VoiceShortcutAdd.Pure.clean("naver.com 추가해줘"));

        // ---- 2) 조사 떼기 (이름 끝 '도'처럼 진짜 글자는 건드리지 않음)
        eq("조사 뗌", "네이버", VoiceShortcutAdd.Pure.stripParticle("네이버를"));
        eq("'에서' 뗌", "구글", VoiceShortcutAdd.Pure.stripParticle("구글에서"));
        eq("'네이버 지도'는 그대로", "네이버 지도", VoiceShortcutAdd.Pure.stripParticle("네이버 지도"));
        eq("한 글자만 남으면 안 뗌", "메가", VoiceShortcutAdd.Pure.stripParticle("메가"));

        // ---- 3) 사전 맞추기 (토큰 0원 1단계)
        eq("네이버 추가해 줘", "https://m.naver.com", url("네이버 추가해 줘"));
        eq("유튜브 사이트 추가", "https://m.youtube.com", url("유튜브 사이트 추가"));
        eq("유튜브 오타(유투브)", "https://m.youtube.com", url("유투브 넣어줘"));
        eq("조사 붙은 말", "https://m.naver.com", url("네이버를 넣어줘"));
        eq("이름 긴 것 먼저 (네이버 지도)", "https://m.map.naver.com", url("네이버 지도 열어줘"));
        eq("별칭 지도", "https://m.map.naver.com", url("지도"));
        eq("영문 별칭", "https://github.com", url("github 바로가기"));
        eq("클로드", "https://claude.ai", url("클로드 추가해줘"));
        eq("챗지피티", "https://chatgpt.com", url("챗지피티 열어줘"));
        eq("특정 이름(당근마켓)", "https://www.daangn.com", url("당근마켓"));
        eq("사전에 없는 곳", null, url("경기도청 바로가기 넣어줘"));
        eq("빈 말은 사전에 없음", null, url(""));

        // ---- 4) 사전 내용: 60곳 이상, 주소는 https, 별칭이 두 곳에 겹치지 않음
        int n = VoiceShortcutAdd.Pure.SITES.length;
        ok("사전 60곳 이상", n >= 60, "" + n);
        List<String> badName = new ArrayList<>();
        List<String> badUrl = new ArrayList<>();
        for (String[] s : VoiceShortcutAdd.Pure.SITES) {
            if (s.length < 3 || s[0].trim().isEmpty()) badName.add(s[0]);
            if (!s[1].startsWith("https://")) badUrl.add(s[1]);
        }
        ok("이름·별칭이 비지 않음", badName.isEmpty(), "" + badName);
        ok("주소는 모두 https", badUrl.isEmpty(), "" + badUrl);
        List<String> keys = new ArrayList<>();
        List<String> owners = new ArrayList<>();
        List<String> dup = new ArrayList<>();
        for (String[] s : VoiceShortcutAdd.Pure.SITES) {
            for (int i = 0; i < s.length; i++) {
                if (i == 1) continue;   // 주소는 여러 곳이 같아도 됨
                String k = VoiceShortcutAdd.Pure.squash(s[i]);
                if (k.isEmpty()) continue;
                int at = keys.indexOf(k);
                if (at < 0) {
                    keys.add(k);
                    owners.add(s[0]);
                } else if (!owners.get(at).equals(s[0])) {
                    dup.add(k + " (" + owners.get(at) + "/" + s[0] + ")");
                }
            }
        }
        ok("같은 별칭이 두 사이트에 없음", dup.isEmpty(), "" + dup);

        // ---- 5) 검색 주소 만들기
        String su = VoiceShortcutAdd.Pure.searchUrl("경기도청");
        ok("검색 주소는 Daum 모바일", su.startsWith(SearchUrls.Pure.DAUM_FREE), su);
        ok("한글 주소 인코딩", su.contains("%EA%B2%BD%EA%B8%B0%EB%8F%84%EC%B2%AD"), su);
        ok("띄어쓰기는 +", VoiceShortcutAdd.Pure.searchUrl("네이버 지도").endsWith("+%EC%A7%80%EB%8F%84"),
                VoiceShortcutAdd.Pure.searchUrl("네이버 지도"));

        // ---- 6) Daum 결과 읽기: 공식 사이트 상자
        VoiceShortcutAdd.Pure.Site gg = VoiceShortcutAdd.Pure.parseDaum(fixture("voice-daum.html"), "경기도청");
        eq("공식 사이트 상자 이름", "경기도청", gg == null ? null : gg.name);
        eq("공식 사이트 상자 주소", "https://www.gg.go.kr/", gg == null ? null : gg.url);

        // ---- 7) Daum 결과 읽기: 상자 없이 일반 결과만 (광고·검색링크는 건너뜀)
        VoiceShortcutAdd.Pure.Site pp = VoiceShortcutAdd.Pure.parseDaum(fixture("voice-daum-link.html"), "뽐뿌");
        eq("일반 결과 주소", "https://www.ppomppu.co.kr/", pp == null ? null : pp.url);
        eq("일반 결과 이름", "뽐뿌 - 뽐뿌커뮤니티", pp == null ? null : pp.name);

        eq("빈 페이지", null, VoiceShortcutAdd.Pure.parseDaum("", "네이버"));
        eq("결과가 없으면 null", null, VoiceShortcutAdd.Pure.parseDaum(fixture("voice-daum-link.html"), "없는이름"));
        eq("사이트 상자는 말한 이름과 상관없이 씀 (그 자리에 뜬 공식 사이트)", "https://www.gg.go.kr/",
                VoiceShortcutAdd.Pure.parseDaum(fixture("voice-daum.html"), "없는이름") == null ? null
                        : VoiceShortcutAdd.Pure.parseDaum(fixture("voice-daum.html"), "없는이름").url);

        // ---- 8) 주소 거르기 (검색엔진·광고는 바로가기로 삼지 않음)
        eq("공식 사이트는 통과", true, VoiceShortcutAdd.Pure.plausible("https://www.gg.go.kr/"));
        eq("다음 검색은 제외", false, VoiceShortcutAdd.Pure.plausible("https://m.search.daum.net/search?q=x"));
        eq("네이버 광고는 제외", false, VoiceShortcutAdd.Pure.plausible("https://ader.naver.com/v1/abc"));
        eq("쿠팡 제휴 링크는 제외", false, VoiceShortcutAdd.Pure.plausible("https://link.coupang.com/re/AFFSDP?x=1"));
        eq("구글 검색은 제외", false, VoiceShortcutAdd.Pure.plausible("https://www.google.com/search?q=x"));
        eq("주소가 아니면 제외", false, VoiceShortcutAdd.Pure.plausible("javascript:;"));

        // ---- 9) 주소·글자 다듬기
        eq("// 주소", "https://a.com/x", VoiceShortcutAdd.Pure.fixUrl("//a.com/x"));
        eq("http 주소는 그대로", "http://a.com", VoiceShortcutAdd.Pure.fixUrl("http://a.com"));
        eq("주소가 아닌 것", "", VoiceShortcutAdd.Pure.fixUrl("javascript:;"));
        eq("직접 입력: 도메인만", "https://gg.go.kr", VoiceShortcutAdd.Pure.fullUrl("gg.go.kr"));
        eq("직접 입력: 이미 주소", "https://gg.go.kr/a", VoiceShortcutAdd.Pure.fullUrl("https://gg.go.kr/a"));
        eq("직접 입력: 주소가 아님", "", VoiceShortcutAdd.Pure.fullUrl("경기도청"));

        eq("&amp;", "R&D", VoiceShortcutAdd.Pure.unescape("R&amp;D"));
        eq("&#39;", "'", VoiceShortcutAdd.Pure.unescape("&#39;"));
        eq("&#x27;", "'", VoiceShortcutAdd.Pure.unescape("&#x27;"));
        eq("&quot;", "\"", VoiceShortcutAdd.Pure.unescape("&quot;"));
        eq("모르는 &는 그대로", "a & b", VoiceShortcutAdd.Pure.unescape("a & b"));
        eq("태그 없애기", "경기도청 - 공식", VoiceShortcutAdd.Pure.stripTags("<b>경기도청</b> - <i>공식</i>"));
        eq("제목 다듬기", "네이버", VoiceShortcutAdd.Pure.tidy("  - 네이버 \n "));
        // ---- 10) Daum 다중 후보 파싱 및 중복 제거
        String candHtml = "<div class=\"item-title\"><a href=\"https:/" + "/www.ppomppu.co.kr/\" class=\"link_txt\">뽐뿌 사이트</a><a href=\"https:/" + "/www.ppomppu.co.kr/sub\" class=\"link_txt\">뽐뿌 사이트 서브</a><a href=\"https:/" + "/www.gg.go.kr/\" class=\"link_txt\">경기도청 사이트</a></div>";
        List<VoiceShortcutAdd.Pure.Site> cands = VoiceShortcutAdd.Pure.parseDaumCandidates(candHtml, "사이트");
        eq("다중 후보 개수", 2, cands.size());
        ok("중복 도메인 제거", cands.size() == 2 && !cands.get(0).url.equals(cands.get(1).url) && cands.get(1).url.contains("gg.go.kr"), String.valueOf(cands));
        VoiceShortcutAdd.Pure.Site topCand = VoiceShortcutAdd.Pure.parseDaum(candHtml, "사이트");
        ok("첫 후보와 parseDaum 일치", topCand != null && !cands.isEmpty() && topCand.url.equals(cands.get(0).url), String.valueOf(topCand));
        
        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
