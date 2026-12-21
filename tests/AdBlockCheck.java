package com.hsh.mybrowser;

import java.util.HashMap;
import java.util.Map;

/**
 * 1.0.0 — Brave adblock-rust에 넘기는 요청 종류 판단(AdBlock.Pure.requestType) 확인. 안드로이드 없이 돈다.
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
