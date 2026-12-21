package com.hsh.mybrowser;

/**
 * 앱 테마 목록 (UiTheme) — 2.0.72 화이트 · 다크 · 누아르.
 * "테마가 두 개뿐"이라고 가정하던 곳(이름 꺼내기·저장값 범위·웹 다크 연동)을 목록으로 바꾼 뒤,
 * 셋 이상에서도 꺼지지 않고 엉뚱한 테마로 바뀌지 않는지 흉내 낸다.
 * 안드로이드 없이 돎. 실행: bash tools/check_compile.sh
 */
public class UiThemeCheck {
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

    /** 웹 다크 연동 한 번: 연동이 켜져 있고 테마를 바꿔야 하면 바꾼 테마, 아니면 그대로 (WebDarkMode.followAppTheme 흉내) */
    static int toggleWebDark(int theme, boolean on, int lastNight) {
        if (!WebDarkMode.Pure.themeFollow(true, on, UiTheme.night(theme))) return theme;
        return UiTheme.forWebDark(theme, on, lastNight);
    }

    public static void main(String[] args) {
        System.out.println("앱 테마 목록 (2.0.72 · UiTheme)");
        // 저장 번호는 폰에 저장된 값 — 바뀌면 안 된다
        eq("화이트 = 0", 0, UiTheme.LIGHT);
        eq("다크 = 1", 1, UiTheme.DARK);
        eq("누아르 = 2", 2, UiTheme.NOIR);
        eq("고른 적 없음 = -1", -1, UiTheme.FOLLOW);
        eq("이름·이름표·밝기 표 길이가 같음", UiTheme.NAMES.length + "," + UiTheme.NAMES.length,
                UiTheme.KEYS.length + "," + UiTheme.NIGHT.length);
        eq("이름", "화이트,다크,누아르", String.join(",", UiTheme.NAMES));
        eq("홈 이름표", "light,dark,noir", String.join(",", UiTheme.KEYS));

        // 범위 밖 값 (예전·다음 APK가 남긴 값) — 꺼지지 않고 화이트/휴대폰 설정으로
        yes("-1은 테마 번호 아님", !UiTheme.valid(-1));
        yes("3은 (아직) 테마 번호 아님", !UiTheme.valid(3));
        yes("99도 아님", !UiTheme.valid(99));
        eq("모르는 번호의 이름 = 화이트 (예외 없음)", "화이트", UiTheme.name(99));
        eq("음수 번호의 이름 = 화이트", "화이트", UiTheme.name(-5));
        eq("모르는 번호의 홈 이름표 = light", "light", UiTheme.key(7));
        eq("모르는 번호를 고르면 화이트로 저장", UiTheme.LIGHT, UiTheme.pick(7));
        eq("누아르를 고르면 누아르로 저장 (예전: 다크가 아니면 화이트)", UiTheme.NOIR, UiTheme.pick(2));

        // 밝기 — 누아르는 시스템에 다크로 알린다
        yes("화이트는 밝은 바탕", !UiTheme.night(UiTheme.LIGHT));
        yes("다크는 어두운 바탕", UiTheme.night(UiTheme.DARK));
        yes("누아르는 어두운 바탕 (values-night·웹 다크 연동이 다크와 같게)", UiTheme.night(UiTheme.NOIR));
        yes("모르는 값은 밝은 쪽", !UiTheme.night(42));
        yes("장식은 누아르만", UiTheme.noir(2) && !UiTheme.noir(1) && !UiTheme.noir(0) && !UiTheme.noir(-1));

        // 지금 테마 (예전에는 isNight()만 봐서 누아르가 다크로 읽혔다)
        eq("누아르로 만든 화면 = 누아르", UiTheme.NOIR, UiTheme.current(UiTheme.NOIR, true));
        eq("다크로 만든 화면 = 다크", UiTheme.DARK, UiTheme.current(UiTheme.DARK, true));
        eq("고른 적 없음 + 휴대폰 다크 = 다크", UiTheme.DARK, UiTheme.current(UiTheme.FOLLOW, true));
        eq("고른 적 없음 + 휴대폰 라이트 = 화이트", UiTheme.LIGHT, UiTheme.current(UiTheme.FOLLOW, false));
        eq("모르는 저장값 + 휴대폰 다크 = 다크 (꺼지지 않음)", UiTheme.DARK, UiTheme.current(9, true));

        // 웹 다크 연동 — 사용자 걱정: 누아르가 연동 때문에 다크/화이트로 바뀌지 않게
        System.out.println("웹 다크 연동 흉내");
        eq("누아르 + 웹 다크 켬 → 누아르 그대로", UiTheme.NOIR, toggleWebDark(UiTheme.NOIR, true, UiTheme.NOIR));
        eq("누아르 + 웹 다크 끔 → 화이트", UiTheme.LIGHT, toggleWebDark(UiTheme.NOIR, false, UiTheme.NOIR));
        eq("화이트(마지막 어두운 = 누아르) + 켬 → 누아르로 돌아감", UiTheme.NOIR,
                toggleWebDark(UiTheme.LIGHT, true, UiTheme.NOIR));
        eq("화이트(마지막 어두운 = 다크) + 켬 → 다크", UiTheme.DARK, toggleWebDark(UiTheme.LIGHT, true, UiTheme.DARK));
        eq("화이트(어두운 테마 기록 없음·이상한 값) + 켬 → 다크", UiTheme.DARK, toggleWebDark(UiTheme.LIGHT, true, 0));
        eq("다크 + 켬 → 다크 그대로", UiTheme.DARK, toggleWebDark(UiTheme.DARK, true, UiTheme.NOIR));
        eq("다크 + 끔 → 화이트", UiTheme.LIGHT, toggleWebDark(UiTheme.DARK, false, UiTheme.DARK));
        eq("화이트 + 끔 → 화이트 그대로", UiTheme.LIGHT, toggleWebDark(UiTheme.LIGHT, false, UiTheme.NOIR));
        // 왕복: 누아르 → 끔 → 켬 → 누아르
        int t = UiTheme.NOIR;
        t = toggleWebDark(t, false, UiTheme.NOIR);
        t = toggleWebDark(t, true, UiTheme.NOIR);
        eq("누아르 → 웹 다크 끔 → 켬 = 누아르로 돌아옴", UiTheme.NOIR, t);
        // 연동이 꺼져 있으면 테마는 절대 안 바뀐다
        yes("연동 꺼짐이면 누아르에서 웹 다크를 꺼도 테마 그대로",
                !WebDarkMode.Pure.themeFollow(false, false, UiTheme.night(UiTheme.NOIR)));

        // 누아르 색표 — 대비
        System.out.println("누아르 색 대비");
        int bg = UiTheme.noirColor("surface");
        yes("본문 글자 4.5:1 이상", UiTheme.contrast(UiTheme.noirColor("on_surface"), bg) >= 4.5);
        yes("보조 글자 4.5:1 이상", UiTheme.contrast(UiTheme.noirColor("on_surface_variant"), bg) >= 4.5);
        yes("보조 글자는 주소창 알약 위에서도 4.5:1",
                UiTheme.contrast(UiTheme.noirColor("on_surface_variant"), UiTheme.noirColor("surface_variant")) >= 4.5);
        yes("강조색 4.5:1 이상", UiTheme.contrast(UiTheme.noirColor("accent"), bg) >= 4.5);
        yes("켜짐 알약(accent_soft) 위 강조색 4.5:1",
                UiTheme.contrast(UiTheme.noirColor("accent"), UiTheme.noirColor("accent_soft")) >= 4.5);
        yes("강조색 면 위 글자(on_accent) 4.5:1",
                UiTheme.contrast(UiTheme.noirColor("on_accent"), UiTheme.noirColor("accent")) >= 4.5);
        yes("가죽결 가장 밝은 곳(#141414)에서도 보조 글자 4.5:1",
                UiTheme.contrast(UiTheme.noirColor("on_surface_variant"), 0xFF141414) >= 4.5);
        yes("은색 테두리는 바탕과 3:1 이상 (구분선으로 보임)", UiTheme.contrast(UiTheme.SILVER, bg) >= 3);
        eq("색표에 없는 이름은 null (다크 자원 값)", null, UiTheme.noirColor("ai_accent"));
        eq("이름 없음도 null", null, UiTheme.noirColor(null));
        yes("흑백만 (색표에 채도 있는 색 없음)", grayOnly());

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }

    static boolean grayOnly() {
        for (String[] kv : UiTheme.NOIR_COLORS) {
            int c = UiTheme.parse(kv[1]);
            int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
            if (r != g || g != b) return false;
        }
        return true;
    }
}
