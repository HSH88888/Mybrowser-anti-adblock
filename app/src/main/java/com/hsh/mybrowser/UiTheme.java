package com.hsh.mybrowser;

/**
 * 앱 테마 목록과 규칙 (2.0.72) — 안드로이드 클래스 없이 도는 순수 로직 (UiThemeCheck가 JDK로 확인).
 *
 * <p>예전에는 "화이트·다크 두 가지"를 곳곳에서 가정했다(이름표를 번호로 바로 꺼내기, 저장값 0/1만 유효,
 * 웹 다크 연동이 화이트/다크만 고르기). 테마가 셋 이상이 되면 그 자리에서 앱이 꺼지거나 엉뚱한 테마로
 * 바뀌므로, 테마마다 <b>이름 · 저장 번호 · 밝음/어두움 바탕</b>을 이 표 한 곳에 둔다.
 *
 * <p><b>새 테마 넣는 법:</b> 아래 세 배열 끝에 한 칸씩 더한다(번호 = 저장값이라 <b>순서를 바꾸지 말 것</b> —
 * 바꾸면 폰에 저장된 테마가 다른 테마로 읽힌다). 어두운 바탕 테마는 시스템에는 "다크"로 알려서
 * values-night 자원·웹 페이지 prefers-color-scheme·웹 다크 연동이 다크와 똑같이 돌게 하고,
 * 색은 `MainActivity.color()`가 테마 색표({@link #NOIR_COLORS})로 바꿔 준다.
 */
final class UiTheme {

    private UiTheme() {
    }

    /** 저장 번호 — Prefs.UI_THEME에 이 값이 들어간다 (바꾸지 말 것) */
    static final int LIGHT = 0, DARK = 1, NOIR = 2;
    /** 고른 적 없음 = 휴대폰 설정(다크 모드)을 따름 */
    static final int FOLLOW = -1;

    /** 메뉴에 보이는 이름 (번호 순서) */
    static final String[] NAMES = {"화이트", "다크", "누아르"};
    /** 홈 HTML의 data-theme 값 (번호 순서) */
    static final String[] KEYS = {"light", "dark", "noir"};
    /** 어두운 바탕인지 (번호 순서) — true면 시스템에는 다크로 알린다 */
    static final boolean[] NIGHT = {false, true, true};

    /** 테마 개수 */
    static int count() {
        return NAMES.length;
    }

    /** 저장값이 테마 번호인지 (FOLLOW·범위 밖·예전 APK가 모르는 값은 false) */
    static boolean valid(int t) {
        return t >= 0 && t < NAMES.length && t < KEYS.length && t < NIGHT.length;
    }

    /** 어두운 바탕 테마인지 — 모르는 값은 밝은 쪽으로 친다 */
    static boolean night(int t) {
        return valid(t) && NIGHT[t];
    }

    /** 이름 — 모르는 값이어도 앱이 꺼지지 않게 화이트 이름을 준다 */
    static String name(int t) {
        return NAMES[valid(t) ? t : LIGHT];
    }

    static String key(int t) {
        return KEYS[valid(t) ? t : LIGHT];
    }

    /**
     * 지금 화면이 쓰는 테마 — 저장값이 테마 번호면 그대로, 고른 적 없거나 모르는 값이면 휴대폰 다크 모드를 따른다.
     * @param saved 화면을 만들 때 읽은 저장값
     * @param systemNight 지금 자원이 다크인지
     */
    static int current(int saved, boolean systemNight) {
        if (valid(saved)) return saved;
        return systemNight ? DARK : LIGHT;
    }

    /** 고른 값을 저장할 번호로 — 모르는 값은 화이트 */
    static int pick(int idx) {
        return valid(idx) ? idx : LIGHT;
    }

    /**
     * 웹 다크 연동(1.0.114)이 켜져 있을 때, 웹 다크를 켜고 끈 뒤 앱 테마를 무엇으로 할지.
     * <ul>
     *   <li>켬: 지금이 어두운 테마(다크·누아르)면 <b>그대로</b> — 누아르가 다크로 바뀌지 않는다.
     *       밝은 테마였으면 마지막으로 쓴 어두운 테마(없거나 모르는 값이면 다크)로.</li>
     *   <li>끔: 지금이 밝은 테마면 그대로, 어두운 테마면 화이트로.</li>
     * </ul>
     * @param lastNight 마지막으로 고른 어두운 테마 (Prefs.UI_THEME_NIGHT)
     */
    static int forWebDark(int current, boolean on, int lastNight) {
        if (on) {
            if (night(current)) return current;
            return night(lastNight) ? lastNight : DARK;
        }
        return night(current) ? LIGHT : current;
    }

    /** 장식(가죽결 바탕·은색 테두리·각진 카드)을 쓰는 테마인지 */
    static boolean noir(int t) {
        return t == NOIR;
    }

    // ------------------------------------------------------------------ 누아르 색표

    /**
     * 누아르 색 — values/colors.xml의 이름 순서 그대로(이름 → 값). 여기 없는 이름은 다크 자원 값을 쓴다.
     * 흑백만: 강조색도 파랑 대신 은백색, 그 위 글자는 검정. 글자 대비는 #0B0B0B 바탕 기준 4.5:1 이상
     * (on_surface 16:1 · on_surface_variant 8:1 · accent 13:1, accent_soft 위 accent 9:1).
     */
    static final String[][] NOIR_COLORS = {
            {"surface", "#0B0B0B"},
            {"surface_variant", "#181818"},
            {"surface_container", "#111111"},
            {"on_surface", "#EDEDED"},
            {"on_surface_variant", "#A8A8A8"},
            {"outline", "#2E2E2E"},
            {"progress_track", "#2E2E2E"},
            {"accent", "#DCDCDC"},
            {"on_accent", "#000000"},
            {"accent_soft", "#2A2A2A"},
    };

    /** 은색 테두리 (동그라미·카드 한 줄) */
    static final int SILVER = 0xFF8D8D8D;
    /** 가는 구분 테두리 (네모 칸) */
    static final int HAIR = 0xFF2E2E2E;

    /** 누아르 색표에서 이름으로 찾기 — 없으면 null (다크 자원 값을 쓰라는 뜻) */
    static Integer noirColor(String name) {
        if (name == null) return null;
        for (String[] kv : NOIR_COLORS) {
            if (kv[0].equals(name)) return parse(kv[1]);
        }
        return null;
    }

    /** "#RRGGBB" → 불투명 색 */
    static int parse(String hex) {
        return 0xFF000000 | Integer.parseInt(hex.substring(1), 16);
    }

    /** 두 색의 대비 (WCAG) — 색표 확인용 */
    static double contrast(int c1, int c2) {
        double l1 = lum(c1), l2 = lum(c2);
        return (Math.max(l1, l2) + 0.05) / (Math.min(l1, l2) + 0.05);
    }

    private static double lum(int c) {
        double r = ch((c >> 16) & 0xFF), g = ch((c >> 8) & 0xFF), b = ch(c & 0xFF);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double ch(int v) {
        double s = v / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }
}
