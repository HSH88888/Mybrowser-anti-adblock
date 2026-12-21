package com.hsh.mybrowser;

/**
 * 인스타그램 화면 모양 고정(IgLayout.Pure)의 폭·배율 계산 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh
 */
public class IgLayoutCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static String r(float f) {
        return String.format(java.util.Locale.ROOT, "%.3f", f);
    }

    public static void main(String[] args) {
        System.out.println("인스타그램 화면 모양 고정 (IgLayout.Pure)");
        eq("앞화면(412)은 그대로", 0, IgLayout.Pure.fitWidth(412, true));
        eq("경계 바로 밑(735)도 그대로", 0, IgLayout.Pure.fitWidth(735, true));
        eq("펼친 세로(750)는 720으로 고정", 720, IgLayout.Pure.fitWidth(750, true));
        eq("펼친 가로(832)도 720", 720, IgLayout.Pure.fitWidth(832, true));
        eq("끄면 고정 안 함", 0, IgLayout.Pure.fitWidth(832, false));
        eq("기본 배율: 앞화면 1", "1.000", r(IgLayout.Pure.baseScale(412, true)));
        eq("기본 배율: 750 → 750/720", "1.042", r(IgLayout.Pure.baseScale(750, true)));
        eq("기본 배율: 끄면 1", "1.000", r(IgLayout.Pure.baseScale(832, false)));
        eq("배율이 기본이면 그대로", "1.000", r(IgLayout.Pure.resetFactor(1.01f, 1f)));
        eq("확대가 남았으면 되돌림 (2배 → ÷2)", "0.500", r(IgLayout.Pure.resetFactor(2f, 1f)));
        eq("저절로 작아졌으면 키움 (0.32 → 기본)", "3.125", r(IgLayout.Pure.resetFactor(0.32f, 1f)));
        eq("폭 고정 기본 배율 기준", "1.000", r(IgLayout.Pure.resetFactor(1.042f, IgLayout.Pure.baseScale(750, true))));
        eq("이상한 값은 그대로", "1.000", r(IgLayout.Pure.resetFactor(0f, 1f)));
        System.out.println(pass + "/" + (pass + fail) + " 통과");
        System.exit(fail == 0 ? 0 : 1);
    }
}
