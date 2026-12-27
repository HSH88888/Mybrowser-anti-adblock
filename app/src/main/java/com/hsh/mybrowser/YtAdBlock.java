package com.hsh.mybrowser;

import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 1.0.3 — 유튜브 자체(1st-party) 광고 경로와 플레이어 광고 스크립트(ad.js) 처리.
 * 1.0.4 — 플레이어가 기다리는 doubleclick 광고 스크립트·광고 ID 요청을 200 OK 서로게이트로 돌려준다.
 *
 * <p>사용자 로그(2026-12-27, m.youtube.com)에서 광고 차단이 켜져 있는데도
 * ① {@code /youtubei/v1/get_watch}·{@code /api/stats/ads}·{@code /ytcs/adview}·
 *    {@code /ytcs/adinteraction}·{@code /s/player/.../ad.js} 가 통과해 광고가 1초쯤 보였고
 * ② 광고가 화면(DOM)에 실제로 붙었다. 같은 도메인(youtube.com) 안의 경로라
 * 호스트 목록·EasyList·List-KR 규칙이 막지 못하므로, 광고 차단이 켜져 있을 때만
 * 이 모듈이 경로를 보고 막는다.
 *
 * <p><b>1.0.4 서로게이트</b> — 1.0.3은 {@code static.doubleclick.net/instream/ad_status.js} 와
 * {@code googleads.g.doubleclick.net/pagead/id} 를 adblock-rust 가 빈 text/plain 으로 막았는데,
 * 플레이어가 그 응답을 실패로 보고 재시도하며 영상 시작이 4~6초 늦어졌다(사용자 제보 — Brave는 지연 없음).
 * Brave처럼 200 OK 본문으로 대신 돌려준다:
 * <ul>
 *   <li>{@code static.doubleclick.net/instream/ad_status.js} → 200 OK {@code application/javascript}
 *       {@code window.google_ad_status = 1;}</li>
 *   <li>{@code googleads.g.doubleclick.net/pagead/id} → 200 OK {@code application/json} {@code {}}</li>
 * </ul>
 * 두 서로게이트는 doubleclick.net 또는 그 하위 도메인에서만, 광고 차단이 켜져 있을 때만,
 * adblock-rust 판정보다 먼저 본다.
 *
 * <p><b>경로 규칙</b> (필터 구문과 같은 뜻):
 * <ul>
 *   <li>{@code ||youtube.com/api/stats/ads}</li>
 *   <li>{@code ||youtube.com/ytcs/adview}</li>
 *   <li>{@code ||youtube.com/ytcs/adinteraction}</li>
 *   <li>{@code ||youtube.com/pagead/}</li>
 *   <li>{@code ||youtube.com/measurement/follow_on/} (1.0.4 — 남아 있던 측정 핑)</li>
 * </ul>
 * 호스트는 youtube.com 또는 그 하위 도메인(m./www./music.)만 본다 — {@code youtube.com.evil.com}·
 * {@code notyoutube.com} 은 아니다. 정상 재생 API({@code /api/stats/watchtime}·
 * {@code /api/stats/qoe}·{@code /youtubei/v1/...})는 막지 않는다.
 *
 * <p><b>ad.js 는 빈 스크립트 200 OK 로 대신 돌려준다.</b>
 * 플레이어는 광고 스크립트가 로드되기를 기다리는데 하드 실패(빈 text/plain·네트워크 오류)로 막으면
 * 플레이어 상태가 깨질 수 있어 {@code application/javascript} 200 OK {@code /* blocked *&#47;} 를 준다.
 * (다른 모든 차단 요청은 기존처럼 빈 text/plain 응답 그대로.)
 *
 * <p>페이지 안의 광고 데이터 지우기·즉시 넘기기는 {@code assets/js/yt_ad_scrub.js}
 * (AdBlock.pageScript가 유튜브 호스트에서만 주입)가 맡는다. 이 파일의 Pure 판단은
 * 안드로이드 없이 {@code tests/YtAdBlockCheck}가 확인한다.
 */
final class YtAdBlock {
    /** 유튜브 광고 아님 */
    static final int KIND_NONE = 0;
    /** 위 유튜브 자체 광고 경로 — 빈 응답으로 막는다 */
    static final int KIND_AD_PATH = 1;
    /** /s/player/.../ad.js — 빈 JS 스텁(200 OK)으로 바꾼다 */
    static final int KIND_AD_SCRIPT = 2;
    /** 1.0.4 — static.doubleclick.net/instream/ad_status.js — 200 OK 서로게이트 스크립트 */
    static final int KIND_AD_STATUS = 3;
    /** 1.0.4 — googleads.g.doubleclick.net/pagead/id — 200 OK 서로게이트 JSON */
    static final int KIND_PAGEAD_ID = 4;

    static final String STUB_JS = "/* blocked */";
    /** 1.0.4 — 플레이어가 기다리는 ad_status.js 서로게이트 본문 */
    static final String AD_STATUS_JS = "window.google_ad_status = 1;\n";
    /** 1.0.4 — pagead/id 서로게이트 본문 (빈 JSON) */
    static final String PAGEAD_ID_JSON = "{}";
    static final String MIME_JS = "application/javascript";
    static final String MIME_JSON = "application/json";
    static final String REASON_AD_PATH = "유튜브 광고 경로 차단";
    static final String REASON_AD_SCRIPT = "유튜브 ad.js 빈 스크립트 대체";
    static final String REASON_AD_STATUS = "서로게이트 ad_status.js (200 OK)";
    static final String REASON_PAGEAD_ID = "서로게이트 pagead/id (200 OK)";

    private YtAdBlock() {
    }

    /** 이 요청의 유튜브 전용 처리 종류 — KIND_NONE / KIND_AD_PATH / KIND_AD_SCRIPT / KIND_AD_STATUS / KIND_PAGEAD_ID */
    static int kind(String url) {
        // 1.0.4 — 서로게이트를 먼저 본다 (adblock-rust 가 빈 text/plain 으로 막기 전에 200 OK 로 돌려주려고)
        if (isAdStatus(url)) return KIND_AD_STATUS;
        if (isPageadId(url)) return KIND_PAGEAD_ID;
        if (isPlayerAdScript(url)) return KIND_AD_SCRIPT;
        if (matchAdPath(url) != null) return KIND_AD_PATH;
        return KIND_NONE;
    }

    /** 호스트가 youtube.com 또는 그 하위 도메인인가 (대소문자 무시, 포트·사용자 정보 제거) */
    static boolean isYoutubeHost(String host) {
        if (host == null) return false;
        String h = host.trim().toLowerCase(Locale.ROOT);
        if (h.isEmpty()) return false;
        return h.equals("youtube.com") || h.endsWith(".youtube.com");
    }

    /** 1.0.4 — 호스트가 doubleclick.net 또는 그 하위 도메인인가 (static.·googleads.g.…) */
    static boolean isDoubleclickHost(String host) {
        if (host == null) return false;
        String h = host.trim().toLowerCase(Locale.ROOT);
        if (h.isEmpty()) return false;
        return h.equals("doubleclick.net") || h.endsWith(".doubleclick.net");
    }

    /** 페이지 주소의 호스트가 youtube.com 또는 하위 도메인인가 — yt_ad_scrub.js 를 넣을 자리 */
    static boolean isYoutubePage(String url) {
        return isYoutubeHost(hostOf(url));
    }

    /**
     * 유튜브 자체 광고 경로면 대응하는 필터 규칙 글을, 아니면 null.
     * 경로 앞뒤가 반드시 끊겨 있어야 한다 ({@code /ytcs/adviewer}·{@code /pageadx} 는 아니다).
     */
    static String matchAdPath(String url) {
        if (!isYoutubeHost(hostOf(url))) return null;
        String path = pathOf(url);
        if (equalsOrChild(path, "/api/stats/ads")) return "||youtube.com/api/stats/ads";
        if (equalsOrChild(path, "/ytcs/adview")) return "||youtube.com/ytcs/adview";
        if (equalsOrChild(path, "/ytcs/adinteraction")) return "||youtube.com/ytcs/adinteraction";
        if (path.startsWith("/pagead/")) return "||youtube.com/pagead/";
        // 1.0.4 — 사용자 로그 159번: www.youtube.com/measurement/follow_on/962985656/?… 가 통과하던 것
        if (path.startsWith("/measurement/follow_on/")) return "||youtube.com/measurement/follow_on/";
        return null;
    }

    /** https://m.youtube.com/s/player/&lt;id&gt;/…/ad.js · www.youtube.com/… — 플레이어 광고 스크립트 */
    static boolean isPlayerAdScript(String url) {
        if (!isYoutubeHost(hostOf(url))) return false;
        String path = pathOf(url);
        return path.startsWith("/s/player/") && path.endsWith("/ad.js")
                && path.length() > "/s/player//ad.js".length();
    }

    /** 1.0.4 — https://static.doubleclick.net/instream/ad_status.js (doubleclick.net 하위 도메인만) */
    static boolean isAdStatus(String url) {
        if (!isDoubleclickHost(hostOf(url))) return false;
        return equalsOrChild(pathOf(url), "/instream/ad_status.js");
    }

    /** 1.0.4 — https://googleads.g.doubleclick.net/pagead/id (doubleclick.net 하위 도메인만) */
    static boolean isPageadId(String url) {
        if (!isDoubleclickHost(hostOf(url))) return false;
        return equalsOrChild(pathOf(url), "/pagead/id");
    }

    /** 막은 ad.js 대신 돌려줄 200 OK 빈 스크립트 응답 (IO 스레드에서 만들어도 안전) */
    static WebResourceResponse stubScriptResponse() {
        return okResponse(MIME_JS, STUB_JS);
    }

    /**
     * 1.0.4 — 서로게이트 종류(ad.js·ad_status.js·pagead/id)의 200 OK 응답. 서로게이트가 아니면 null.
     * 헤더는 CORS 허용 + 캐시 금지 (스크립트가 페이지 출처에서 로드되는 것을 막지 않게).
     */
    static WebResourceResponse surrogateResponse(int kind) {
        String mime = surrogateMime(kind);
        if (mime == null) return null;
        return okResponse(mime, surrogateBody(kind));
    }

    /** 1.0.4 — 서로게이트 본문 (ad.js → STUB_JS, ad_status.js → AD_STATUS_JS, pagead/id → PAGEAD_ID_JSON). 아니면 null */
    static String surrogateBody(int kind) {
        if (kind == KIND_AD_SCRIPT) return STUB_JS;
        if (kind == KIND_AD_STATUS) return AD_STATUS_JS;
        if (kind == KIND_PAGEAD_ID) return PAGEAD_ID_JSON;
        return null;
    }

    /** 1.0.4 — 서로게이트 MIME (스크립트 2종 → application/javascript, pagead/id → application/json). 아니면 null */
    static String surrogateMime(int kind) {
        if (kind == KIND_AD_SCRIPT || kind == KIND_AD_STATUS) return MIME_JS;
        if (kind == KIND_PAGEAD_ID) return MIME_JSON;
        return null;
    }

    /** 1.0.4 — 서로게이트 공통 헤더 (CORS 허용 + 캐시 금지) */
    static Map<String, String> corsHeaders() {
        Map<String, String> headers = new HashMap<>();
        headers.put("Access-Control-Allow-Origin", "*");
        headers.put("Cache-Control", "no-store");
        return headers;
    }

    private static WebResourceResponse okResponse(String mime, String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        return new WebResourceResponse(mime, "utf-8", 200, "OK", corsHeaders(), new ByteArrayInputStream(bytes));
    }

    private static boolean equalsOrChild(String path, String base) {
        return path.equals(base) || path.startsWith(base + "/");
    }

    /** 주소에서 호스트만 소문자로 (스킴·경로·포트·아이디:비밀번호 제외). 없으면 "" */
    static String hostOf(String url) {
        if (url == null) return "";
        String u = url.trim();
        if (u.isEmpty()) return "";
        int sep = u.indexOf("://");
        String rest = sep >= 0 ? u.substring(sep + 3) : u;
        int end = rest.length();
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        rest = rest.substring(0, end);
        int at = rest.lastIndexOf('@');
        if (at >= 0) rest = rest.substring(at + 1);
        if (rest.startsWith("[")) {   // IPv6 [::1]:8080
            int close = rest.indexOf(']');
            if (close > 0) rest = rest.substring(0, close + 1);
        } else {
            int colon = rest.indexOf(':');
            if (colon >= 0) rest = rest.substring(0, colon);
        }
        return rest.toLowerCase(Locale.ROOT);
    }

    /** 주소의 경로만 (쿼리·#조각 제외, '/'로 시작하거나 빈 글). 스킴·호스트만 있으면 "/" */
    static String pathOf(String url) {
        if (url == null) return "";
        String u = url.trim();
        int hash = u.indexOf('#');
        if (hash >= 0) u = u.substring(0, hash);
        int q = u.indexOf('?');
        if (q >= 0) u = u.substring(0, q);
        int sep = u.indexOf("://");
        String rest = sep >= 0 ? u.substring(sep + 3) : u;
        int slash = rest.indexOf('/');
        if (slash < 0) return sep >= 0 ? "/" : "";
        return rest.substring(slash);
    }
}
