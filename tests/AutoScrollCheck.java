package com.hsh.mybrowser;

/**
 * 자동 스크롤 속도 직접 정하기(AutoScroll.Pure)의 저장값 읽기·슬라이더 칸 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 */
public class AutoScrollCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static String s(int[] v) {
        return AutoScroll.Pure.format(v);
    }

    public static void main(String[] args) {
        System.out.println("자동 스크롤 속도 (AutoScroll.Pure)");
        eq("저장 안 했으면 처음 값", "40,90,180", s(AutoScroll.Pure.parse(null)));
        eq("저장값 그대로", "25,120,400", s(AutoScroll.Pure.parse("25,120,400")));
        eq("빈칸·공백 허용", "25,120,400", s(AutoScroll.Pure.parse(" 25 , 120,400 ")));
        eq("순서는 사용자 자유", "300,50,100", s(AutoScroll.Pure.parse("300,50,100")));
        eq("범위 밖 칸만 처음 값", "40,600,180", s(AutoScroll.Pure.parse("5,600,601")));
        eq("숫자 아닌 칸만 처음 값", "40,95,180", s(AutoScroll.Pure.parse("abc,95,")));
        eq("칸 수가 다르면 전부 처음 값", "40,90,180", s(AutoScroll.Pure.parse("10,20")));
        eq("망가진 값", "40,90,180", s(AutoScroll.Pure.parse("@@@")));
        eq("parse가 처음 값을 바꾸지 않음", "40,90,180", s(AutoScroll.Pure.DEFAULTS));

        int n = AutoScroll.Pure.steps();
        eq("첫 칸 = 10", 10, AutoScroll.Pure.valueAt(0));
        eq("마지막 칸 = 600", 600, AutoScroll.Pure.valueAt(n - 1));
        eq("작은 값은 5씩", 15, AutoScroll.Pure.valueAt(1));
        boolean up = true, inRange = true;
        for (int p = 1; p < n; p++) {
            int v = AutoScroll.Pure.valueAt(p);
            if (v <= AutoScroll.Pure.valueAt(p - 1)) up = false;
            if (v < AutoScroll.Pure.MIN || v > AutoScroll.Pure.MAX) inRange = false;
        }
        eq("칸이 커질수록 값도 커짐", true, up);
        eq("모든 칸이 범위 안", true, inRange);
        boolean round = true;
        for (int p = 0; p < n; p++) if (AutoScroll.Pure.posOf(AutoScroll.Pure.valueAt(p)) != p) round = false;
        eq("값 → 칸 → 값이 그대로", true, round);
        eq("처음 값 40·90·180이 칸에 딱 맞음", "40,90,180", AutoScroll.Pure.valueAt(AutoScroll.Pure.posOf(40)) + ","
                + AutoScroll.Pure.valueAt(AutoScroll.Pure.posOf(90)) + "," + AutoScroll.Pure.valueAt(AutoScroll.Pure.posOf(180)));
        eq("칸에 없는 값은 가까운 칸", 330 - 5, AutoScroll.Pure.valueAt(AutoScroll.Pure.posOf(330)));
        eq("느낌: 40", "읽으며 보기", AutoScroll.Pure.feel(40));
        eq("느낌: 600", "아주 빠르게", AutoScroll.Pure.feel(600));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        System.exit(fail == 0 ? 0 : 1);
    }
}
