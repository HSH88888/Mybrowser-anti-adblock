package com.hsh.mybrowser;

/**
 * 재생 속도(PlaybackSpeed.Pure)의 목록·다음 값·저장값 해석·글자 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 */
public class PlaybackSpeedCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("재생 속도 (PlaybackSpeed.Pure)");
        StringBuilder all = new StringBuilder();
        for (int p : PlaybackSpeed.Pure.PCTS) all.append(PlaybackSpeed.Pure.num(p)).append(' ');
        eq("목록 글 (0.5~3배 9개)", "0.5 0.75 1 1.25 1.5 1.75 2 2.5 3 ", all.toString());
        eq("기본 1배", 100, PlaybackSpeed.Pure.DEFAULT);
        eq("다음 값: 1 → 1.25", 125, PlaybackSpeed.Pure.next(100));
        eq("다음 값: 2 → 2.5", 250, PlaybackSpeed.Pure.next(200));
        eq("다음 값: 3 → 0.5 (한 바퀴)", 50, PlaybackSpeed.Pure.next(300));
        eq("다음 값: 0.75 → 1", 100, PlaybackSpeed.Pure.next(75));
        eq("다음 값: 목록에 없는 값 → 1배 다음", 125, PlaybackSpeed.Pure.next(133));
        // 아홉 번 누르면 제자리
        int p = 100;
        for (int i = 0; i < PlaybackSpeed.Pure.PCTS.length; i++) p = PlaybackSpeed.Pure.next(p);
        eq("아홉 번 누르면 제자리", 100, p);
        eq("저장값 그대로 (150)", 150, PlaybackSpeed.Pure.normalize(150));
        eq("망가진 저장값 (0) → 1배", 100, PlaybackSpeed.Pure.normalize(0));
        eq("망가진 저장값 (-50) → 1배", 100, PlaybackSpeed.Pure.normalize(-50));
        eq("목록 밖 저장값 (400) → 1배", 100, PlaybackSpeed.Pure.normalize(400));
        eq("indexOf 1.75배", 5, PlaybackSpeed.Pure.indexOf(175));
        eq("indexOf 없는 값", -1, PlaybackSpeed.Pure.indexOf(110));
        eq("버튼 글 1×", "1×", PlaybackSpeed.Pure.pillText(100));
        eq("버튼 글 0.75×", "0.75×", PlaybackSpeed.Pure.pillText(75));
        eq("메뉴 글 1.5배", "1.5배", PlaybackSpeed.Pure.name(150));
        eq("메뉴 글 2.5배", "2.5배", PlaybackSpeed.Pure.name(250));
        eq("자바스크립트 숫자 1.25", "1.25", PlaybackSpeed.Pure.num(125));
        eq("자바스크립트 숫자 3", "3", PlaybackSpeed.Pure.num(300));
        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
