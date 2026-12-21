package com.hsh.mybrowser;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.2 — 「광고 데이터 추출」 AdDebugLog 확인 (안드로이드 없이 돈다).
 *
 * <ul>
 *   <li>링 버퍼: 최신 300건만 남기고 total/blocked/allowed를 계속 센다.</li>
 *   <li>스레드 안전: 여러 스레드가 동시에 record하고 읽어도 예외·개수 어긋남이 없다.</li>
 *   <li>가림: 주소의 쿼리 값(토큰)·#조각·아이디:비밀번호를 지우고 키 이름만 남긴다.</li>
 *   <li>글 모양: [1] 기본 정보 · [2] 최근 네트워크 요청 · [3] DOM 광고 의심 요소.</li>
 * </ul>
 */
public class AdDebugCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static void yes(String name, boolean ok) {
        eq(name, true, ok);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("광고 데이터 추출 (AdDebugLog)");

        // ---- 링 버퍼: 최신 300건 · 누적 개수
        AdDebugLog.clear();
        for (int i = 1; i <= 400; i++) {
            AdDebugLog.record(i % 2 == 0, i % 3 == 0 ? "script" : "image",
                    "https://ads.example.com/item/" + i + ".js?token=SECRET" + i,
                    "ads.example.com", "https://news.example.com/a?q=1", "규칙 일치");
        }
        eq("CAP 300 — 버퍼 크기", 300, AdDebugLog.size());
        eq("누적 전체 400", 400, AdDebugLog.total());
        eq("누적 막음 200", 200, AdDebugLog.blocked());
        eq("누적 통과 200", 200, AdDebugLog.allowed());
        List<AdDebugLog.Entry> snap = AdDebugLog.snapshot();
        eq("스냅샷 크기", 300, snap.size());
        yes("가장 오래 남은 것은 101번째", snap.get(0).url.contains("/item/101.js"));
        yes("가장 최신은 400번째", snap.get(snap.size() - 1).url.contains("/item/400.js"));
        yes("기록 주소에 쿼리 값(SECRET)이 없다", !snap.get(0).url.contains("SECRET"));
        yes("기록 주소에 쿼리 키(token)는 남는다", snap.get(0).url.endsWith("?token"));
        eq("발생 페이지는 호스트만", "news.example.com", snap.get(0).sourceHost);
        eq("이유 보존", "규칙 일치", snap.get(0).reason);

        // ---- 동시에 쓰고 읽기 (스레드 안전)
        AdDebugLog.clear();
        final int threads = 6, each = 150;
        List<Thread> ws = new ArrayList<>();
        final boolean[] readerError = {false};
        Thread reader = new Thread(() -> {
            try {
                for (int i = 0; i < 300; i++) {
                    List<AdDebugLog.Entry> s = AdDebugLog.snapshot();
                    if (s.size() > AdDebugLog.CAP) readerError[0] = true;
                }
            } catch (Throwable t) {
                readerError[0] = true;
            }
        });
        for (int t = 0; t < threads; t++) {
            final int id = t;
            Thread w = new Thread(() -> {
                for (int i = 0; i < each; i++) {
                    AdDebugLog.record(i % 2 == 0, "xhr", "https://t" + id + ".example.com/" + i,
                            "t" + id + ".example.com", "https://page.example.com/", "통과");
                }
            });
            ws.add(w);
        }
        reader.start();
        for (Thread w : ws) w.start();
        for (Thread w : ws) w.join();
        reader.join();
        eq("동시 기록 — 버퍼는 CAP 유지", AdDebugLog.CAP, AdDebugLog.size());
        eq("동시 기록 — 누적 개수 정확", threads * each, AdDebugLog.total());
        eq("동시 기록 — 막음+통과=전체", AdDebugLog.total(), AdDebugLog.blocked() + AdDebugLog.allowed());
        yes("동시에 읽어도 예외 없음", !readerError[0]);

        // ---- 주소 가림 (cleanUrl)
        eq("쿼리 값·#조각·아이디:비밀번호 제거",
                "https://example.com:8443/ads/banner.js?token&id&utm",
                AdDebugLog.Pure.cleanUrl("https://user:pass@Example.com:8443/ads/banner.js?token=SECRET&id=42&utm=abc#frag"));
        eq("값 없는 쿼리도 키만", "http://a.com/p?id", AdDebugLog.Pure.cleanUrl("http://a.com/p?id=1"));
        eq("쿼리 없는 주소 그대로", "https://news.example.com/article/123",
                AdDebugLog.Pure.cleanUrl("https://news.example.com/article/123"));
        eq("data: 주소는 앞부분만", "data:…", AdDebugLog.Pure.cleanUrl("data:image/png;base64,AAAA"));
        eq("null → 빈 문자열", "", AdDebugLog.Pure.cleanUrl(null));
        String longUrl = "https://example.com/" + repeat('a', 400) + "?k=secret";
        String cut = AdDebugLog.Pure.cleanUrl(longUrl);
        eq("긴 주소는 200자 + …", AdDebugLog.MAX_URL + 1, cut.length());
        yes("자른 주소 끝이 …", cut.endsWith("…"));
        yes("비밀번호·토큰이 남지 않는다", !cut.contains("pass") && !cut.contains("SECRET"));
        eq("쿼리 키가 8개를 넘으면 8개까지", "https://a.com/?a&b&c&d&e&f&g&h",
                AdDebugLog.Pure.cleanUrl("https://a.com/?a=1&b=2&c=3&d=4&e=5&f=6&g=7&h=8&i=9"));

        // ---- 호스트
        eq("hostOf — 아이디·포트 제거", "m.example.com", AdDebugLog.Pure.hostOf("https://user:pw@m.example.com:8080/a?b=1"));
        eq("hostOf — 소문자", "example.com", AdDebugLog.Pure.hostOf("https://EXAMPLE.com/Path"));
        eq("hostOf — 없음", "", AdDebugLog.Pure.hostOf(null));
        eq("hostOf — IPv6", "[::1]", AdDebugLog.Pure.hostOf("http://[::1]:8080/x"));

        // ---- 광고 패턴
        yes("id ad-banner → 의심", AdDebugLog.Pure.isAdSuspect("ad-banner", "", "", ""));
        yes("class adsbygoogle → 의심", AdDebugLog.Pure.isAdSuspect("", "adsbygoogle", "", ""));
        yes("class sponsored-box → 의심", AdDebugLog.Pure.isAdSuspect("", "sponsored-box", "", ""));
        yes("class header → 아님", !AdDebugLog.Pure.isAdSuspect("", "header", "", ""));
        yes("id download → 아님", !AdDebugLog.Pure.isAdSuspect("download", "", "", ""));
        yes("class shadow → 아님", !AdDebugLog.Pure.isAdSuspect("", "shadow", "", ""));
        yes("src googlesyndication → 의심", AdDebugLog.Pure.isAdSuspect("", "", "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", ""));
        yes("src cdn 정상 → 아님", !AdDebugLog.Pure.isAdSuspect("", "", "https://cdn.example.com/app.js", ""));
        yes("href coupang → 의심", AdDebugLog.Pure.isAdSuspect("", "", "", "https://www.coupang.com/vp/products/1"));
        yes("href 정상 → 아님", !AdDebugLog.Pure.isAdSuspect("", "", "", "https://news.example.com/a"));

        // ---- 필터 줄 수 · 코스메틱 셀렉터
        eq("cosmeticSelectors", 2, AdDebugLog.Pure.cosmeticSelectors(".ad,.banner{display:none!important}"));
        eq("cosmeticSelectors 빈 글", 0, AdDebugLog.Pure.cosmeticSelectors(""));
        String filter = "! comment\n[Adblock Plus 2.0]\n||ads.example.com^\n# 주석\n##.ad-banner\n\n@@||ok.example.com^\n";
        eq("filterLines — 주석·빈 줄 제외", 3, AdDebugLog.Pure.filterLines(filter));

        // ---- 보고서 글
        AdDebugLog.clear();
        AdDebugLog.record(true, "script", "https://ad.doubleclick.net/x.js?uid=SECRET", "ad.doubleclick.net",
                "https://news.example.com/a?q=1", "규칙 일치");
        AdDebugLog.record(false, "image", "https://img.example.com/a.png", "img.example.com",
                "https://news.example.com/a?q=1", "통과");
        AdDebugLog.Meta m = new AdDebugLog.Meta();
        m.timeKst = "2026-12-22 08:38:00 KST";
        m.appVersion = "1.0.2 (versionCode 3)";
        m.packageName = "com.hsh.mybrowser.adblock";
        m.pageUrl = AdDebugLog.Pure.cleanUrl("https://news.example.com/a?q=SECRET");
        m.pageTitle = "뉴스\n제목";
        m.adblockOn = true;
        m.filterStatus = "사용자 90줄 + EasyList 83000줄";
        m.cosmeticStatus = "숨김 셀렉터 2개 · 40자";
        m.blockedOnPage = 1;
        m.blockedTotal = 5;
        String report = AdDebugLog.buildReport(m, null);
        yes("[1] 기본 정보 있음", report.contains("[1] 기본 정보"));
        yes("[2] 최근 네트워크 요청 있음", report.contains("[2] 최근 네트워크 요청"));
        yes("[3] 페이지 DOM 광고 의심 요소 있음", report.contains("[3] 페이지 DOM 광고 의심 요소"));
        yes("버전·시각·주소·제목 기록", report.contains("1.0.2 (versionCode 3)") && report.contains("2026-12-22 08:38:00 KST")
                && report.contains("https://news.example.com/a?q") && report.contains("뉴스 제목"));
        yes("blocked/allowed 줄과 누적 개수", report.contains("blocked | script | ad.doubleclick.net")
                && report.contains("allowed | image | img.example.com") && report.contains("전체 2건 · 막음 1건 · 통과 1건"));
        yes("주소 값(SECRET)이 보고서에 없다", !report.contains("SECRET"));
        yes("스냅샷 없으면 그렇게 적는다", report.contains("DOM 스냅샷을 가져오지 못했어요"));
        String withSnap = AdDebugLog.buildReport(m, "{\"iframes\":[],\"suspects\":[]}");
        yes("스냅샷 JSON이 들어간다", withSnap.contains("{\"iframes\":[],\"suspects\":[]}"));
        AdDebugLog.clear();
        yes("기록 없으면 (기록된 요청이 없어요)", AdDebugLog.buildReport(m, null).contains("(기록된 요청이 없어요)"));

        // ---- KST 시각
        yes("kst()는 서울 시간", AdDebugLog.kst(0).startsWith("1970-01-01 09:00:00"));
        yes("entryTime()은 HH:mm:ss", AdDebugLog.entryTime(0).equals("09:00:00"));

        System.out.println(fail == 0 ? "  전부 통과 (" + pass + ")" : "  실패 " + fail + " / 통과 " + pass);
        if (fail > 0) System.exit(1);
    }

    static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }
}
