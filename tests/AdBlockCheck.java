package com.hsh.mybrowser;

import java.util.HashMap;
import java.util.Map;

/**
 * 1.0.0 — Brave adblock-rust에 넘기는 요청 종류 판단(AdBlock.Pure.requestType) 확인. 안드로이드 없이 돈다.
 * 1.0.1 — shouldInterceptRequest(IO 스레드)에서 view.getUrl() 대신 쓰는 Referer 헤더 읽기(AdBlock.Pure.referer) 확인.
 */
public class AdBlockCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("광고 차단 요청 종류·호스트 목록 (AdBlock.Pure)");

        // Sec-Fetch-Dest 헤더 우선
        Map<String, String> h = new HashMap<>();
        h.put("sec-fetch-dest", "script");
        eq("Sec-Fetch-Dest script", "script", AdBlock.Pure.requestType(h, "https://a.kr/x"));
        h.put("Sec-Fetch-Dest", "style");
        eq("Sec-Fetch-Dest style → stylesheet", "stylesheet", AdBlock.Pure.requestType(h, "https://a.kr/x"));
        h.put("Sec-Fetch-Dest", "iframe");
        eq("Sec-Fetch-Dest iframe → sub_frame", "sub_frame", AdBlock.Pure.requestType(h, "https://a.kr/x"));
        h.put("Sec-Fetch-Dest", "empty");
        eq("Sec-Fetch-Dest empty → xhr", "xhr", AdBlock.Pure.requestType(h, "https://a.kr/x"));
        h.put("Sec-Fetch-Dest", "image");
        eq("Sec-Fetch-Dest image → image", "image", AdBlock.Pure.requestType(h, "https://a.kr/x"));

        // 헤더가 없으면 확장자로 짐작 (쿼리·해시는 무시)
        eq("확장자 .js → script", "script", AdBlock.Pure.requestType(null, "https://a.kr/ads/x.js?v=1"));
        eq("확장자 .css → stylesheet", "stylesheet", AdBlock.Pure.requestType(null, "https://a.kr/x.css#h"));
        eq("확장자 .png → image", "image", AdBlock.Pure.requestType(null, "https://a.kr/p.gif"));
        eq("확장자 .html → sub_frame", "sub_frame", AdBlock.Pure.requestType(null, "https://a.kr/frame.html"));
        eq("확장자 .mp4 → media", "media", AdBlock.Pure.requestType(null, "https://a.kr/v.mp4"));
        eq("모르는 주소 → other", "other", AdBlock.Pure.requestType(null, "https://a.kr/api/track"));

        // 1.0.1 — 발생 페이지: Referer 헤더(대소문자 무시) → 없으면 null (호출부가 volatile currentUrl로 넘어감)
        eq("Referer 없음 → null", null, AdBlock.Pure.referer(null));
        eq("헤더 비어 있음 → null", null, AdBlock.Pure.referer(new HashMap<>()));
        Map<String, String> ref = new HashMap<>();
        ref.put("Referer", "https://news.example.com/a");
        eq("Referer 헤더 그대로", "https://news.example.com/a", AdBlock.Pure.referer(ref));
        Map<String, String> low = new HashMap<>();
        low.put("referer", " https://m.example.kr/page " );
        eq("소문자 referer·앞뒤 공백 제거", "https://m.example.kr/page", AdBlock.Pure.referer(low));
        Map<String, String> upper = new HashMap<>();
        upper.put("REFERER", "https://example.org/");
        eq("대문자 REFERER", "https://example.org/", AdBlock.Pure.referer(upper));
        Map<String, String> empty = new HashMap<>();
        empty.put("Referer", "   ");
        eq("Referer 값이 공백뿐 → null", null, AdBlock.Pure.referer(empty));
        Map<String, String> other = new HashMap<>();
        other.put("Origin", "https://ads.example.com");
        other.put("User-Agent", "Mozilla/5.0");
        eq("Referer가 아닌 헤더는 무시", null, AdBlock.Pure.referer(other));

        // 예전 호스트 목록 호환 (도메인·하위 도메인)
        java.util.Set<String> hosts = new java.util.HashSet<>();
        hosts.add("doubleclick.net");
        hosts.add("adnxs.com");
        eq("호스트 목록: doubleclick.net", true, AdBlock.Pure.blocked(hosts, "ad.doubleclick.net"));
        eq("호스트 목록: 관계없는 도메인", false, AdBlock.Pure.blocked(hosts, "example.com"));

        System.out.println(fail == 0 ? "  전부 통과 (" + pass + ")" : "  실패 " + fail + " / 통과 " + pass);
        if (fail > 0) System.exit(1);
    }
}
