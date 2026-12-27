package com.hsh.mybrowser;

import android.content.res.AssetManager;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 광고 차단: 차단 목록(assets/adblock.txt)과 막은 개수
 *
 * <p>1.0.89: 광고 차단이 켜져 있을 때 유튜브 영상 페이지(/watch?v=…, /shorts/…)에만
 * yt_ad_reload.js를 함께 넣어, 영상 광고가 뜨면 자동 새로고침한다.
 * **2.0.80:** 기본은 횟수 제한 없음(광고가 뜰 때마다) — 더보기 › 영상 › 광고 새로고침 횟수 제한을 켜면
 * 영상당 5번으로 막는다(`Prefs.YT_AD_LIMIT` → `__mybYtAdLimit(...)`).
 */
final class AdBlock implements Feature {
    final MainActivity a;

    AdBlock(MainActivity a) {
        this.a = a;
    }

    final Set<String> blockHosts = new HashSet<>();
    final AtomicInteger blockedOnPage = new AtomicInteger();
    final AtomicInteger blockedTotal = new AtomicInteger();

    /** 1.0.2 — 「광고 데이터 추출」에 적을 필터 목록 적재 상태 (UI 스레드가 읽고, 백그라운드 적재 스레드가 쓴다) */
    private volatile String debugFilter = "아직 불러오는 중";
    /** 1.0.2 — 마지막으로 페이지에 넣은 코스메틱 CSS 상태 (pageScript가 쓴다) */
    private volatile String debugCosmetic = "아직 계산 전";

    String debugFilterStatus() {
        return debugFilter;
    }

    String debugCosmeticStatus() {
        return debugCosmetic;
    }

    boolean isBlocked(String host) {
        // 2.0.79 — Rust 광고 차단 엔진이 있으면 그 판정 (같은 규칙)
        int byEngine = Engine.adBlocked(host);
        if (byEngine >= 0) return byEngine == 1;
        return Pure.blocked(blockHosts, host);
    }

    /**
     * 1.0.0 — 광고·추적 요청 하나를 판정한다.
     * URL 경로 패턴·리소스 종류·발생 페이지(referer)까지 Brave adblock-rust 엔진에 넘기고,
     * 엔진이 아직 안 붙었으면(첫 적재 전·.so 없음) 예전 호스트 목록으로 넘어간다.
     */
    boolean shouldBlock(String url, String sourceUrl, String requestType, String host) {
        int byEngine = Engine.adBlockedRequest(url, sourceUrl, requestType);
        if (byEngine >= 0) return byEngine == 1;
        if (host == null || host.isEmpty()) return false;
        return isBlocked(host);
    }

    /** 새 페이지: 이 페이지에서 막은 개수를 0부터 */
    @Override
    public void onPageStarted(String url) {
        blockedOnPage.set(0);
    }

    /** 앱이 가려질 때 지금까지 막은 개수 저장 */
    @Override
    public void onPause() {
        a.prefs.edit().putInt(Prefs.BLOCKED_TOTAL, blockedTotal.get()).apply();
        // 2.0.53 — 앱이 화면 밖: 백그라운드 재생 중엔 keep_visible.js가 '보이는 중'으로 속이므로 페이지는 모른다.
        //   광고 새로고침에 직접 알려 새로고침 대신 그 자리에서 넘기게 (새로고침하면 화면 밖에선 다시 재생되지 않아 멈췄다)
        inBg = true;
        tellBg();
    }

    @Override
    public void onResume() {
        inBg = false;
        tellBg();
    }

    /** 앱이 화면 밖인지 (onPause~onResume) — 새 페이지에 넣을 때도 이어 준다 */
    private boolean inBg = false;

    private void tellBg() {
        if (a.web != null && a.adblockOn) a.web.evaluateJavascript("window.__mybYtAdBg&&__mybYtAdBg(" + inBg + ")", null);
    }

    /** 광고 자리 숨기기 (광고 차단이 켜져 있을 때) + 유튜브 영상 광고는 자동 새로고침 (기본 무제한 · 옵션 켜면 영상당 5번) */
    @Override
    public String pageScript(String url) {
        if (!a.adblockOn) return "";
        // 1.0.0 — Brave adblock-rust의 이 페이지 전용 코스메틱 필터(셀렉터 숨김·예외)를 보강한다
        String cosmetic = Engine.adBlockCosmetic(url);
        if (cosmetic == null) cosmetic = "";
        // 1.0.2 — 「광고 데이터 추출」에 적을 코스메틱 CSS 상태 (이 페이지에 실제로 넣은 것)
        debugCosmetic = cosmetic.isEmpty()
                ? "없음 (이 페이지는 숨길 셀렉터 0개)"
                : "숨김 셀렉터 " + AdDebugLog.Pure.cosmeticSelectors(cosmetic) + "개 · " + cosmetic.length() + "자";
        String base = Js.AD_HIDE + cosmetic;
        // 1.0.3 — 유튜브 호스트에만 광고 데이터 스크럽 + 즉시 넘기기 스크립트를 넣는다
        // (광고 차단이 켜져 있을 때만 이 함수가 불리고, 스크립트도 호스트 확인·중복 주입 가드를 둔다)
        if (YtAdBlock.isYoutubePage(url)) base += Js.YT_AD_SCRUB;
        if (!ytVideoPage(url)) return base;
        return base + Js.YT_AD_RELOAD + "__mybYtAdReload(true);__mybYtAdBg(" + inBg + ");"
                + "__mybYtAdLimit(" + Prefs.ytAdLimit(a.prefs) + ");";
    }

    /**
     * 2.0.80 — 광고 새로고침 횟수 제한을 **지금 열린 탭에 바로** 알린다 (설정 스위치를 누를 때).
     * 페이지를 다시 받지 않아도 다음 광고부터 바뀐 값으로 판단한다. 광고 차단이 꺼져 있으면 스크립트가 없으니 아무것도 안 한다.
     */
    void applyAdLimit() {
        if (a.web == null || !a.adblockOn) return;
        a.web.evaluateJavascript("window.__mybYtAdLimit&&__mybYtAdLimit(" + Prefs.ytAdLimit(a.prefs) + ")", null);
    }

    /**
     * 유튜브 영상 페이지인지 (/watch?v=…, /shorts/…) — 자동 새로고침을 넣을 자리.
     * 유튜브 홈·검색·재생목록·youtu.be와 다른 사이트(인스타그램·네이버 등)에는 넣지 않는다.
     * 페이지 안에서도 yt_ad_reload.js가 호스트·주소를 다시 확인한다.
     *
     * <p>1.0.116: 주소 판단을 순수 자바({@link Pure#ytVideoPage})로 옮겼다 — ⛶ 비율 자동 적용 판단이
     * <b>같은 규칙</b>을 썼는데, 그 판단을 안드로이드 없이 `tests/VideoControlsCheck`가 주소 문자열로
     * 확인할 수 있어야 해서다(규칙은 여전히 한 곳). **1.0.128:** 전체화면 진입이 저장한 비율을 자동으로
     * 걸지 않게 되면서 비율 쪽은 이 규칙을 쓰지 않는다(자동 적용 자체가 없어짐) — 자동 새로고침은 그대로.
     */
    static boolean ytVideoPage(String url) {
        return Pure.ytVideoPage(url);
    }

    void loadBlockList() {
        // 1.0.1 — 백그라운드 스레드가 Activity의 getAssets()를 부르지 않도록 UI 스레드에서 미리 잡아 둔다
        // (앱이 닫혀도 안전하고, Activity를 오래 붙들지 않는다)
        final AssetManager assets = a.getApplicationContext().getAssets();
        // 사용자 목록(adblock.txt)은 작아서 바로 읽는다 — 엔진 준비 전·로딩 중에도 이 목록으로 막는다
        StringBuilder all = new StringBuilder();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(assets.open("adblock.txt"), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                all.append(line).append('\n');
                line = line.trim().toLowerCase(Locale.ROOT);
                if (!line.isEmpty() && !line.startsWith("#")) blockHosts.add(line);
            }
        } catch (Exception ignored) {
        }
        final String custom = all.toString();
        final int customLines = AdDebugLog.Pure.filterLines(custom);
        debugFilter = "불러오는 중 · 사용자 " + customLines + "줄";
        // EasyList(약 2MB) + List-KR 목록은 커서 엔진 만들기(파싱·최적화)까지 백그라운드 스레드에서 한다
        // — 앱 첫 화면이 멈추지 않고, 다 만들어지면 통째로 바꿔 끼운다(Engine 쪽 Mutex).
        Thread t = new Thread(() -> {
            String easy = readAsset(assets, "adblock_easylist.txt");
            String kr = readAsset(assets, "list_kr.txt");
            if (easy == null || kr == null) {
                int n = Engine.adBlockLoad(custom);   // 표준 목록이 없으면 예전처럼 사용자 목록만으로
                debugFilter = "사용자 " + customLines + "줄 (EasyList/List-KR 없음) · 엔진 규칙 "
                        + (n >= 0 ? n + "줄" : "없음 — 자바 호스트 목록 " + blockHosts.size() + "개");
                return;
            }
            int easyLines = AdDebugLog.Pure.filterLines(easy);
            int krLines = AdDebugLog.Pure.filterLines(kr);
            int n = Engine.adBlockLoadLists(custom, easy, kr);
            debugFilter = "사용자 " + customLines + "줄 + EasyList " + easyLines + "줄 + List-KR " + krLines
                    + "줄 · 엔진 규칙 " + (n >= 0 ? n + "줄 (adblock-rust 적재됨)" : "없음 — 자바 호스트 목록 " + blockHosts.size() + "개");
        }, "adblock-load");
        t.setDaemon(true);
        t.start();
    }

    /** assets의 글 파일 하나 전체를 읽는다 (없으면 null). 1.0.1: 넘겨받은 AssetManager만 쓴다 */
    private static String readAsset(AssetManager assets, String name) {
        try (InputStream in = assets.open(name);
             BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            StringBuilder b = new StringBuilder(1 << 20);
            String line;
            while ((line = r.readLine()) != null) b.append(line).append('\n');
            return b.toString();
        } catch (Exception e) {
            return null;
        }
    }

    /** 주소 문자열만 보는 판단들 — 안드로이드 없이 돎 (`tests/VideoControlsCheck.java`) */
    static final class Pure {
        private Pure() {
        }

        /**
         * 1.0.1 — shouldInterceptRequest는 웹뷰 IO 스레드(Chrome_IOThread)에서 불린다.
         * 거기서 `view.getUrl()`을 부르면 스레드 예외로 즉시 죽으므로, 이 요청이 일어난 페이지는
         * 요청 헤더의 Referer(대소문자 무시)에서 먼저 얻는다. 없으면 null → 호출부가 volatile
         * `MainActivity.currentUrl`(UI 스레드가 갱신)로 넘어간다.
         *
         * <p>안드로이드 클래스 없이 도는 순수 함수라 `tests/AdBlockCheck`가 확인한다.
         */
        static String referer(Map<String, String> headers) {
            if (headers == null) return null;
            for (Map.Entry<String, String> e : headers.entrySet()) {
                if (e.getKey() != null && e.getKey().equalsIgnoreCase("Referer")) {
                    String v = e.getValue();
                    if (v == null) return null;
                    v = v.trim();
                    return v.isEmpty() ? null : v;
                }
            }
            return null;
        }

        /**
         * WebView는 요청 종류를 직접 알려주지 않으므로 `Sec-Fetch-Dest` 헤더(크로미움 웹뷰가 보냄)를
         * 먼저 보고, 없으면 주소 확장자로 짐작한다 — adblock-rust가 아는 종류 이름으로.
         */
        static String requestType(Map<String, String> headers, String url) {
            String dest = null;
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (e.getKey() != null && e.getKey().equalsIgnoreCase("Sec-Fetch-Dest")) {
                        dest = e.getValue();
                        break;
                    }
                }
            }
            if (dest != null) {
                String d = dest.trim().toLowerCase(Locale.ROOT);
                if (d.equals("script")) return "script";
                if (d.equals("style")) return "stylesheet";
                if (d.equals("image")) return "image";
                if (d.equals("iframe") || d.equals("frame")) return "sub_frame";
                if (d.equals("empty")) return "xhr";
                if (d.equals("document")) return "document";
                if (d.equals("font")) return "font";
                if (d.equals("video") || d.equals("audio") || d.equals("track")) return "media";
                if (d.equals("worker") || d.equals("sharedworker")) return "script";
            }
            String u = url == null ? "" : url.toLowerCase(Locale.ROOT);
            int q = u.indexOf('?');
            if (q >= 0) u = u.substring(0, q);
            int h = u.indexOf('#');
            if (h >= 0) u = u.substring(0, h);
            if (u.endsWith(".js") || u.endsWith(".mjs")) return "script";
            if (u.endsWith(".css")) return "stylesheet";
            if (u.endsWith(".png") || u.endsWith(".jpg") || u.endsWith(".jpeg") || u.endsWith(".gif")
                    || u.endsWith(".webp") || u.endsWith(".svg") || u.endsWith(".ico") || u.endsWith(".bmp")) return "image";
            if (u.endsWith(".woff") || u.endsWith(".woff2") || u.endsWith(".ttf") || u.endsWith(".otf")) return "font";
            if (u.endsWith(".mp4") || u.endsWith(".webm") || u.endsWith(".mp3") || u.endsWith(".m3u8") || u.endsWith(".ts")) return "media";
            if (u.endsWith(".html") || u.endsWith(".htm")) return "sub_frame";
            return "other";
        }

        /**
         * 차단 목록과 호스트 맞추기 (자바 쪽 원래 규칙 · 엔진이 없을 때) — 호스트가 목록에 있으면 막고,
         * 없으면 첫 점 앞을 하나씩 떼며 상위 도메인도 본다. `tests/EngineCheck`가 Rust 엔진과 견줄 때도 쓴다.
         */
        static boolean blocked(Set<String> hosts, String host) {
            String h = host.toLowerCase(Locale.ROOT);
            while (true) {
                if (hosts.contains(h)) return true;
                int dot = h.indexOf('.');
                if (dot < 0) return false;
                h = h.substring(dot + 1);
                if (h.indexOf('.') < 0) return false;
            }
        }

        /**
         * 유튜브 영상 페이지인지 (/watch?v=…, /shorts/…) — 홈 피드·검색·재생목록·`youtu.be`는 아님.
         * `android.net.Uri` 대신 문자열만 보므로 `tests/VideoControlsCheck`가 그대로 확인한다
         * (`Uri.parse`는 안드로이드에서만 돌아 확인할 수 없음).
         */
        /**
         * 광고 감지 알림 글 (2.0.48 · 2.0.79에서 새로고침 한도를 5번으로) — 모르는 kind면 "".
         * 2.0.80: 제한을 안 켜면(limit = false) "(n/5)" 대신 "(n번째)" — 5번을 넘어도 맞는 글이게.
         */
        static String adNotice(String kind, int n) {
            return adNotice(kind, n, true);
        }

        static String adNotice(String kind, int n, boolean limit) {
            int c = Math.max(1, n);
            if ("reload".equals(kind)) return limit
                    ? "광고 감지 → 새로고침 (" + c + "/5)"
                    : "광고 감지 → 새로고침 (" + c + "번째)";
            if ("limit".equals(kind)) return "광고 감지 · 이 영상은 새로고침 5번을 다 써서 그대로 둬요";
            if ("skip".equals(kind)) return "광고 감지 → 전체화면이라 새로고침 대신 그 자리에서 넘겨요";   // 2.0.52
            return "";
        }

        /** 일반 영상 페이지(/watch)인지 — 쇼츠 제외. 앱 실행 후 첫 영상 1회 새로고침 자리 (2.0.48) */
        static boolean ytWatchPage(String url) {
            if (!ytVideoPage(url)) return false;
            String u = url.toLowerCase(Locale.ROOT);
            int s = u.indexOf("://");
            String rest = u.substring(s + 3);
            int slash = rest.indexOf('/');
            return slash >= 0 && rest.substring(slash).startsWith("/watch");
        }

        static boolean ytVideoPage(String url) {
            if (url == null) return false;
            String u = url.trim();
            int s = u.indexOf("://");
            if (s < 0) return false;
            String rest = u.substring(s + 3);
            int hash = rest.indexOf('#');
            if (hash >= 0) rest = rest.substring(0, hash);
            int slash = rest.indexOf('/');
            String h = (slash < 0 ? rest : rest.substring(0, slash)).toLowerCase(Locale.ROOT);
            int at = h.indexOf('@');                   // 아이디·비밀번호가 붙은 주소
            if (at >= 0) h = h.substring(at + 1);
            int colon = h.indexOf(':');                 // 포트
            if (colon >= 0) h = h.substring(0, colon);
            if (!(h.equals("youtube.com") || h.endsWith(".youtube.com"))) return false;
            String pq = slash < 0 ? "" : rest.substring(slash);
            int q = pq.indexOf('?');
            String path = q < 0 ? pq : pq.substring(0, q);
            if (path.equals("/watch")) return hasParam(q < 0 ? "" : pq.substring(q + 1), "v");
            return path.startsWith("/shorts/") && path.length() > "/shorts/".length();
        }

        /** 쿼리에 name 값이 있는지 — `?v=`처럼 비어 있어도 있으면 true (`Uri.getQueryParameter`가 null이 아닌 것과 같음) */
        static boolean hasParam(String query, String name) {
            for (String part : query.split("&")) {
                int eq = part.indexOf('=');
                if ((eq < 0 ? part : part.substring(0, eq)).equals(name)) return true;
            }
            return false;
        }
    }
}
