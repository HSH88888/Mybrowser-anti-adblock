package com.hsh.mybrowser;

import java.util.HashMap;
import java.util.Map;

/**
 * 사이트별 글자 크기(SiteTextZoom)의 사이트 이름·찾기 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 */
public class SiteTextZoomCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("사이트별 글자 크기 (SiteTextZoom)");
        eq("www. 뗌", "instagram.com", SiteTextZoom.siteKey("www.instagram.com"));
        eq("m. 뗌", "youtube.com", SiteTextZoom.siteKey("m.youtube.com"));
        eq("mobile. 뗌", "twitter.com", SiteTextZoom.siteKey("mobile.twitter.com"));
        eq("대문자·끝 점", "naver.com", SiteTextZoom.siteKey("WWW.Naver.COM."));
        eq("다른 하위 도메인은 그대로", "music.youtube.com", SiteTextZoom.siteKey("music.youtube.com"));
        eq("m.만 있으면 m (뗄 게 없음)", "m", SiteTextZoom.siteKey("m."));
        eq("null 호스트", null, SiteTextZoom.siteKey(null));
        eq("빈 호스트", null, SiteTextZoom.siteKey(""));

        Map<String, Integer> m = new HashMap<>();
        m.put("instagram.com", 120);
        m.put("youtube.com", 100);
        m.put("music.youtube.com", 90);
        eq("같은 이름", 120, SiteTextZoom.lookup(m, "www.instagram.com", 110));
        eq("하위 도메인 → 상위 값", 100, SiteTextZoom.lookup(m, "studio.youtube.com", 110));
        eq("가장 긴 이름 우선", 90, SiteTextZoom.lookup(m, "music.youtube.com", 110));
        eq("없는 사이트 → 기본", 110, SiteTextZoom.lookup(m, "www.naver.com", 110));
        eq("이름 일부만 같은 건 아님 (notinstagram.com)", 110, SiteTextZoom.lookup(m, "notinstagram.com", 110));
        eq("null 호스트 → 기본", 110, SiteTextZoom.lookup(m, null, 110));
        eq("빈 목록 → 기본", 100, SiteTextZoom.lookup(new HashMap<>(), "www.instagram.com", 100));
        eq("matchKey: 상위 이름", "youtube.com", SiteTextZoom.matchKey(m, "m.youtube.com"));
        eq("matchKey: 없음", null, SiteTextZoom.matchKey(m, "daum.net"));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        System.exit(fail == 0 ? 0 : 1);
    }
}
