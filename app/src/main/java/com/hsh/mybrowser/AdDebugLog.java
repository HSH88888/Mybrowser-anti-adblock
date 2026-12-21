package com.hsh.mybrowser;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * 1.0.2 — 「광고 데이터 추출」용 최근 네트워크 요청 기록(링 버퍼 300건)과 보고서 글.
 *
 * <p>사용자 요청: "마이브라우저 안티 애드블록 아직도 광고가 뜨거든. 데이터 추출버튼만들어주면 광고나올때 알려줄께" —
 * 광고가 뜬 화면에서 버튼 한 번으로 ① 지금 페이지·엔진 상태 ② 최근 요청 300건 ③ 페이지의 광고 의심 DOM을
 * 한 글(.txt)으로 뽑아 보내 주게 한다.
 *
 * <p>· {@code shouldInterceptRequest}(웹뷰 IO 스레드)가 {@link #record}로 한 줄씩 남기고, UI 스레드가
 *   {@link #snapshot()}·{@link #buildReport}로 읽는다 → 모든 접근을 하나의 잠금으로 감싼다(Concurrent 모음 없이도
 *   안전, 300건이라 O(1) 삽입·삭제).
 * · <b>안드로이드 클래스 없이 도는 순수 자바</b> — {@code tests/AdDebugCheck}가 버퍼 한도·스레드 안전·주소 가림·글 모양을
 *   확인한다. 화면·WebView·클립보드·공유는 {@link AdDebugExport}가 맡는다.
 * · <b>비밀값은 남기지 않는다.</b> 헤더(쿠키·Authorization)는 아예 받지 않고, 주소는 쿼리 값·#조각·아이디:비밀번호를
 *   지우고 키 이름만 남긴다({@link Pure#cleanUrl}).
 */
final class AdDebugLog {

    /** 링 버퍼 크기 — 최신 300건만 남긴다 (메모리 작게) */
    static final int CAP = 300;
    /** 기록 주소 최대 길이 */
    static final int MAX_URL = 200;

    private static final Object LOCK = new Object();
    private static final ArrayDeque<Entry> RING = new ArrayDeque<>();
    private static int total;
    private static int blockedCount;
    private static int allowedCount;

    private AdDebugLog() {
    }

    /** 요청 한 건 — 헤더·본문은 담지 않는다 (주소·호스트·발생 페이지 호스트·종류·결과·이유만) */
    static final class Entry {
        final long time;
        final boolean blocked;
        final String type;
        final String host;
        final String url;
        final String sourceHost;
        final String reason;

        Entry(long time, boolean blocked, String type, String host, String url, String sourceHost, String reason) {
            this.time = time;
            this.blocked = blocked;
            this.type = type == null || type.isEmpty() ? "other" : type;
            this.host = host == null ? "" : host;
            this.url = url == null ? "" : url;
            this.sourceHost = sourceHost == null ? "" : sourceHost;
            this.reason = reason == null ? "" : reason;
        }
    }

    /** 보고서 첫 칸(기본 정보) — 안드로이드 쪽(AdDebugExport)이 채운다 */
    static final class Meta {
        String timeKst = "";
        String appVersion = "";
        String packageName = "";
        String pageUrl = "";
        String pageTitle = "";
        boolean adblockOn;
        String filterStatus = "";
        String cosmeticStatus = "";
        int blockedOnPage;
        int blockedTotal;
    }

    /**
     * 요청 하나를 기록한다 — 웹뷰 IO 스레드에서 불려도 된다(값만 받는다, WebView 메서드 없음).
     * 주소·호스트는 여기서 바로 가린다.
     */
    static void record(boolean blocked, String type, String url, String host, String page, String reason) {
        long now = System.currentTimeMillis();
        String cleanHost = host == null ? "" : host.trim().toLowerCase(Locale.ROOT);
        if (cleanHost.isEmpty()) cleanHost = Pure.hostOf(url);
        Entry e = new Entry(now, blocked, type, cleanHost, Pure.cleanUrl(url), Pure.hostOf(page), reason);
        synchronized (LOCK) {
            RING.addLast(e);
            while (RING.size() > CAP) RING.removeFirst();
            total++;
            if (blocked) blockedCount++;
            else allowedCount++;
        }
    }

    /** 지금까지 기록한 요청 수 (링 버퍼를 넘어가도 계속 센다) */
    static int total() {
        synchronized (LOCK) {
            return total;
        }
    }

    static int blocked() {
        synchronized (LOCK) {
            return blockedCount;
        }
    }

    static int allowed() {
        synchronized (LOCK) {
            return allowedCount;
        }
    }

    /** 링 버퍼에 든 건수 (최대 CAP) */
    static int size() {
        synchronized (LOCK) {
            return RING.size();
        }
    }

    /** 오래된 것 → 최신 순으로 복사본 */
    static List<Entry> snapshot() {
        synchronized (LOCK) {
            return new ArrayList<>(RING);
        }
    }

    /** 기록 모두 지우기 (시험이 쓰고, 앱에서는 부르지 않는다) */
    static void clear() {
        synchronized (LOCK) {
            RING.clear();
            total = 0;
            blockedCount = 0;
            allowedCount = 0;
        }
    }

    // ------------------------------------------------------------------ 보고서 글

    static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

    static {
        TIME_FMT.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
    }

    static String kst(long ms) {
        synchronized (TIME_FMT) {
            return TIME_FMT.format(new Date(ms));
        }
    }

    static String entryTime(long ms) {
        synchronized (TIME_FMT) {
            return TIME_FMT.format(new Date(ms)).substring(11);   // HH:mm:ss (앞의 날짜 11글자 뒤)
        }
    }

    /**
     * 보고서 글 전체. snapshotJson = 페이지에서 받은 DOM 광고 의심 요소 JSON(없으면 null → 그렇게 적는다).
     * 형식은 사람이 읽고 그대로 붙여 보내기 쉬운 일반 텍스트(UTF-8).
     */
    static String buildReport(Meta m, String snapshotJson) {
        List<Entry> list = snapshot();
        int t = total(), b = blocked(), al = allowed();
        StringBuilder sb = new StringBuilder(1 << 14);
        sb.append("=== MyBrowser Anti AdBlock · 광고 데이터 추출 ===\n\n");

        sb.append("[1] 기본 정보\n");
        sb.append("- 시각(KST): ").append(nz(m.timeKst)).append('\n');
        sb.append("- 앱: MyBrowser Anti AdBlock ").append(nz(m.appVersion));
        if (m.packageName != null && !m.packageName.isEmpty()) sb.append(" (").append(m.packageName).append(')');
        sb.append('\n');
        sb.append("- 페이지 주소: ").append(nz(m.pageUrl)).append('\n');
        sb.append("- 페이지 제목: ").append(nz(oneline(m.pageTitle))).append('\n');
        sb.append("- 광고 차단: ").append(m.adblockOn ? "켜짐" : "꺼짐").append('\n');
        sb.append("- 필터 목록: ").append(nz(m.filterStatus)).append('\n');
        sb.append("- 코스메틱 CSS: ").append(nz(m.cosmeticStatus)).append('\n');
        sb.append("- 막은 개수: 이 페이지 ").append(m.blockedOnPage).append("개 / 앱 전체 ")
                .append(m.blockedTotal).append("개\n\n");

        sb.append("[2] 최근 네트워크 요청 (링 버퍼 최신 ").append(CAP).append("건)\n");
        sb.append("- 누적: 전체 ").append(t).append("건 · 막음 ").append(b).append("건 · 통과 ")
                .append(al).append("건\n");
        sb.append("- 형식: 번호 | 시각(KST) | 결과 | 종류 | 호스트 | 발생 페이지 | 이유 | URL\n");
        if (list.isEmpty()) {
            sb.append("(기록된 요청이 없어요)\n");
        } else {
            for (int i = 0; i < list.size(); i++) {
                Entry e = list.get(i);
                sb.append(pad3(i + 1)).append(" | ")
                        .append(entryTime(e.time)).append(" | ")
                        .append(e.blocked ? "blocked" : "allowed").append(" | ")
                        .append(e.type).append(" | ")
                        .append(e.host).append(" | ")
                        .append(e.sourceHost).append(" | ")
                        .append(e.reason).append(" | ")
                        .append(e.url).append('\n');
            }
        }
        sb.append('\n');

        sb.append("[3] 페이지 DOM 광고 의심 요소 (최대 80개 · JSON)\n");
        if (snapshotJson == null || snapshotJson.trim().isEmpty()) {
            sb.append("(DOM 스냅샷을 가져오지 못했어요 — 페이지를 새로고침한 뒤 다시 눌러 주세요)\n");
        } else {
            sb.append(snapshotJson.trim()).append('\n');
        }
        sb.append("\n=== 끝 ===\n");
        return sb.toString();
    }

    private static String nz(String s) {
        return s == null || s.isEmpty() ? "(없음)" : s;
    }

    private static String oneline(String s) {
        if (s == null) return "";
        return s.replace('\r', ' ').replace('\n', ' ').trim();
    }

    private static String pad3(int n) {
        if (n < 10) return "00" + n;
        if (n < 100) return "0" + n;
        return String.valueOf(n);
    }

    // ------------------------------------------------------------------ 순수 계산 (시험이 확인)

    /** 주소 문자열만 보는 순수 함수들 — 안드로이드 클래스 없이 돎 */
    static final class Pure {
        private Pure() {
        }

        /**
         * 내보낼 주소를 깨끗하게: 아이디:비밀번호·#조각·쿼리 값(토큰)을 지우고 **키 이름만** 남긴다.
         *   https://user:pass@Example.com/a/b.js?token=SECRET&id=42#x  →  https://example.com/a/b.js?token&id
         * data:·blob:·javascript: 주소는 앞부분만 남긴다. 200자가 넘으면 자른다.
         */
        static String cleanUrl(String url) {
            if (url == null) return "";
            String u = url.trim();
            if (u.isEmpty()) return "";
            String low = u.toLowerCase(Locale.ROOT);
            if (low.startsWith("data:")) return "data:…";
            if (low.startsWith("blob:")) return "blob:…";
            if (low.startsWith("javascript:")) return "javascript:…";
            int hash = u.indexOf('#');
            if (hash >= 0) u = u.substring(0, hash);

            String scheme = "";
            String rest = u;
            int sep = u.indexOf("://");
            if (sep >= 0) {
                scheme = u.substring(0, sep + 3).toLowerCase(Locale.ROOT);
                rest = u.substring(sep + 3);
            }
            int slash = rest.indexOf('/');
            int q = rest.indexOf('?');
            String authority;
            String tail = "";
            if (slash < 0 && q < 0) {
                authority = rest;
            } else if (slash < 0) {
                authority = rest.substring(0, q);
                tail = rest.substring(q);
            } else if (q < 0 || slash < q) {
                authority = rest.substring(0, slash);
                tail = rest.substring(slash);
            } else {
                authority = rest.substring(0, q);
                tail = rest.substring(q);
            }
            int at = authority.lastIndexOf('@');
            if (at >= 0) authority = authority.substring(at + 1);   // 아이디:비밀번호 지움
            authority = authority.toLowerCase(Locale.ROOT);

            String path = "";
            String query = "";
            int tq = tail.indexOf('?');
            if (tq >= 0) {
                path = tail.substring(0, tq);
                query = tail.substring(tq + 1);
            } else {
                path = tail;
            }
            // 쿼리: 값은 버리고 키 이름만 (8개까지 · 빈 키·너무 긴 키 제외)
            StringBuilder keys = new StringBuilder();
            if (!query.isEmpty()) {
                int n = 0;
                for (String part : query.split("&")) {
                    if (part.isEmpty()) continue;
                    int eq = part.indexOf('=');
                    String k = eq < 0 ? part : part.substring(0, eq);
                    k = k.trim();
                    if (k.isEmpty() || k.length() > 40) continue;
                    if (n++ >= 8) break;
                    if (keys.length() > 0) keys.append('&');
                    keys.append(k);
                }
            }
            String out = scheme + authority + path;
            if (keys.length() > 0) out += "?" + keys;
            if (out.length() > MAX_URL) out = out.substring(0, MAX_URL) + "…";
            return out;
        }

        /** 주소에서 호스트만 소문자로 (스킴·경로·포트·아이디:비밀번호 제외). 없으면 "" */
        static String hostOf(String url) {
            if (url == null) return "";
            String u = url.trim();
            if (u.isEmpty()) return "";
            int hash = u.indexOf('#');
            if (hash >= 0) u = u.substring(0, hash);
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

        static final String[] SHORT = {"ad", "ads", "advert", "dfp", "nam"};
        static final String[] LONG = {"advert", "banner", "sponsor", "popup", "floating", "coupang", "kakao",
                "adsbygoogle", "taboola", "outbrain", "mgid", "criteo", "doubleclick", "googlesyndication",
                "adfit", "adpopcorn"};

        /** 낱말 조각이 광고 이름인지 — 짧은 말(ad·ads…)은 조각과 정확히 같을 때만, 긴 말은 조각 안에 들어 있으면 */
        static boolean adToken(String text) {
            if (text == null || text.isEmpty()) return false;
            String[] toks = text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+");
            for (String t : toks) {
                if (t.isEmpty()) continue;
                for (String s : SHORT) if (t.equals(s)) return true;
                for (String l : LONG) if (t.contains(l)) return true;
            }
            return false;
        }

        /** id·class·src·href 중 광고 패턴이 있는지 (페이지 스냅샷과 같은 규칙) */
        static boolean isAdSuspect(String id, String cls, String src, String href) {
            if (adToken(id) || adToken(cls)) return true;
            if (isAdUrl(src) || isAdUrl(href)) return true;
            return false;
        }

        static boolean isAdUrl(String url) {
            if (url == null || url.isEmpty()) return false;
            String u = url.trim();
            String low = u.toLowerCase(Locale.ROOT);
            if (low.startsWith("data:") || low.startsWith("javascript:")) return false;
            int q = u.indexOf('?');
            if (q >= 0) u = u.substring(0, q);
            int h = u.indexOf('#');
            if (h >= 0) u = u.substring(0, h);
            String host = hostOf(u);
            String rest = u;
            int sep = u.indexOf("://");
            if (sep >= 0) rest = u.substring(sep + 3);
            int slash = rest.indexOf('/');
            String path = slash < 0 ? "" : rest.substring(slash);
            return adToken(host + "/" + path);
        }

        /** 필터 목록 글의 규칙 줄 수 — 빈 줄·! 주석·[헤더]·# 한 글자 주석 제외 (Rust count_lines와 같은 규칙) */
        static int filterLines(String text) {
            if (text == null || text.isEmpty()) return 0;
            int n = 0;
            for (String raw : text.split("\n", -1)) {
                String l = raw.trim();
                if (l.isEmpty() || l.startsWith("!") || l.startsWith("[")) continue;
                if (l.startsWith("#") && !(l.startsWith("##") || l.startsWith("#@")
                        || l.startsWith("#?") || l.startsWith("#$"))) continue;
                n++;
            }
            return n;
        }

        /** 코스메틱 CSS 한 덩어리(`셀렉터1,셀렉터2{display:none!important}`)의 숨김 셀렉터 수 */
        static int cosmeticSelectors(String css) {
            if (css == null || css.isEmpty()) return 0;
            int brace = css.indexOf('{');
            String head = brace >= 0 ? css.substring(0, brace) : css;
            head = head.trim();
            if (head.isEmpty()) return 0;
            return head.split(",").length;
        }
    }
}
