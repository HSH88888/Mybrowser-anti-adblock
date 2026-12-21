package com.hsh.mybrowser;

import android.webkit.WebSettings;

import org.json.JSONObject;

import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 사이트별 웹 글자 크기 (예: 유튜브 100%, 인스타그램 120%).
 * - 저장: Prefs.SITE_TEXT_ZOOM = JSON {"instagram.com":120, ...}. 한 번도 저장 안 했으면 DEFAULT_JSON.
 * - 따로 정하지 않은 사이트·홈 화면은 '모든 사이트 기본'(Prefs.textZoom)을 따름.
 * - 주소가 바뀔 때마다(BrowserWebView.Client의 onPageStarted·doUpdateVisitedHistory — 유튜브·인스타그램은
 *   페이지를 다시 읽지 않고 주소만 바꿈) apply()로 적용. 번역 창(aiWeb)은 늘 '모든 사이트 기본'.
 * - 사이트 이름·찾기는 안드로이드 없이 도는 static 함수(siteKey·matchKey·lookup)로 — tests/java에서 확인.
 */
final class SiteTextZoom implements Feature {
    final MainActivity a;

    SiteTextZoom(MainActivity a) {
        this.a = a;
    }

    /** 처음 설치했을 때의 사이트별 값 (사용자 요청: 인스타그램 120%, 유튜브는 기본 100%라 따로 없음) */
    static final String DEFAULT_JSON = "{\"instagram.com\":120}";
    static final int MIN = 30, MAX = 300;

    private Map<String, Integer> cache; // 저장된 값을 읽어 둔 것 (저장할 때 새로 씀)

    // ------------------------------------------------------------------ 안드로이드 없이 도는 부분

    /** 호스트 → 사이트 이름: 소문자, 앞의 www.·m.·mobile. 를 뗌 (www.instagram.com → instagram.com) */
    static String siteKey(String host) {
        if (host == null) return null;
        String h = host.trim().toLowerCase(Locale.ROOT);
        while (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        for (String p : new String[]{"www.", "m.", "mobile."}) {
            if (h.startsWith(p) && h.length() > p.length()) h = h.substring(p.length());
        }
        return h.isEmpty() ? null : h;
    }

    /** 이 호스트에 적용되는 저장 이름: 같은 이름, 없으면 가장 긴 상위 도메인(music.youtube.com → youtube.com). 없으면 null */
    static String matchKey(Map<String, Integer> map, String host) {
        String k = siteKey(host);
        if (k == null || map == null) return null;
        if (map.containsKey(k)) return k;
        String best = null;
        for (String key : map.keySet()) {
            if (key != null && !key.isEmpty() && k.endsWith("." + key)
                    && (best == null || key.length() > best.length())) best = key;
        }
        return best;
    }

    /** 이 호스트의 글자 크기 (따로 정한 값이 없으면 global) */
    static int lookup(Map<String, Integer> map, String host, int global) {
        String key = matchKey(map, host);
        Integer v = key == null ? null : map.get(key);
        return v == null ? global : v;
    }

    // ------------------------------------------------------------------ 저장

    /** 저장된 사이트별 값. JSON이 망가져 있어도 앱이 죽지 않게 기본값으로 */
    Map<String, Integer> sites() {
        if (cache != null) return cache;
        Map<String, Integer> m = parse(a.prefs.getString(Prefs.SITE_TEXT_ZOOM, null));
        if (m == null) m = parse(DEFAULT_JSON);
        if (m == null) m = new TreeMap<>();
        cache = m;
        return m;
    }

    private static Map<String, Integer> parse(String json) {
        if (json == null) return null;
        try {
            JSONObject o = new JSONObject(json);
            Map<String, Integer> m = new TreeMap<>();
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String raw = it.next();
                String k = siteKey(raw);
                int v = o.optInt(raw, -1);
                if (k != null && v >= MIN && v <= MAX) m.put(k, v);
            }
            return m;
        } catch (Exception e) {
            return null;
        }
    }

    private void save(Map<String, Integer> m) {
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, Integer> e : m.entrySet()) o.put(e.getKey(), (int) e.getValue());
            a.prefs.edit().putString(Prefs.SITE_TEXT_ZOOM, o.toString()).apply();
        } catch (Exception ignored) {
        }
        cache = m;
    }

    // ------------------------------------------------------------------ 주소 → 값

    /** 사이트별 설정을 쓸 수 있는 주소인지 (홈 화면·호스트 없는 주소는 아님) */
    static boolean hasSite(String url) {
        return url != null && !MainActivity.isHome(url) && siteKey(LinkRouter.host(url)) != null;
    }

    /** 이 주소에 적용되는 글자 크기 */
    int zoomFor(String url) {
        int global = Prefs.textZoom(a.prefs);
        if (!hasSite(url)) return global;
        return lookup(sites(), LinkRouter.host(url), global);
    }

    /** 메뉴에 보여 줄 사이트 이름 (따로 정한 상위 도메인이 있으면 그 이름). 홈 화면이면 null */
    String siteName(String url) {
        if (!hasSite(url)) return null;
        String host = LinkRouter.host(url);
        String key = matchKey(sites(), host);
        return key != null ? key : siteKey(host);
    }

    /** 이 사이트에 따로 정한 값이 있는지 */
    boolean hasOwn(String url) {
        return hasSite(url) && matchKey(sites(), LinkRouter.host(url)) != null;
    }

    /** 주소가 바뀔 때마다 그 사이트 글자 크기로 */
    @Override
    public void onUrlChanged(String url) {
        apply(url);
    }

    /** 지금 페이지에 맞는 글자 크기를 적용 (같으면 그대로 — 쓸데없이 다시 그리지 않게) */
    void apply(String url) {
        if (a.web == null) return;
        int z = zoomFor(url);
        WebSettings s = a.web.getSettings();
        if (s.getTextZoom() != z) s.setTextZoom(z);
    }

    // ------------------------------------------------------------------ 메뉴에서 바꾸기

    void setSite(String url, int z) {
        String name = siteName(url);
        if (name == null) return;
        Map<String, Integer> m = new TreeMap<>(sites());
        m.put(name, z);
        save(m);
        apply(a.currentUrl);
    }

    /** 이 사이트 값을 지우고 기본을 따름. 지운 이름(없으면 null) */
    String clearSite(String url) {
        if (!hasSite(url)) return null;
        String key = matchKey(sites(), LinkRouter.host(url));
        if (key == null) return null;
        Map<String, Integer> m = new TreeMap<>(sites());
        m.remove(key);
        save(m);
        apply(a.currentUrl);
        return key;
    }

    void setGlobal(int z, String url) {
        a.prefs.edit().putInt(Prefs.TEXT_ZOOM, z).apply();
        a.translator.setTextZoom(z);
        apply(url);
    }
}
