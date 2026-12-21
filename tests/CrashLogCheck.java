package com.hsh.mybrowser;

/**
 * 앱이 꺼진 이유 기록(CrashLog.Pure) 확인 — 안드로이드 없이 돎 (2.0.47).
 * 실행: bash tools/check_compile.sh
 */
public class CrashLogCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("꺼진 이유 글 만들기·요약");
        String trace = "java.lang.IllegalStateException: The specified child already has a parent.\n"
                + "\tat android.view.ViewGroup.addViewInner(ViewGroup.java:5285)\n"
                + "\tat com.hsh.mybrowser.ExtensionHub.flowFsCtrl(ExtensionHub.java:963)\n"
                + "\tat com.hsh.mybrowser.ExtensionHub.syncFsSub(ExtensionHub.java:760)\n";
        // 2026-11-25 19:00:00 KST = 10:00:00 UTC
        long t = 1795600800000L;
        String text = CrashLog.Pure.format(t, "2.0.47-ag", "main", trace);
        eq("머리에 시각(한국 시간)", true, text.startsWith("시각: 2026-11-25 19:00:00"));
        eq("머리에 버전·스레드", true, text.contains("버전: 2.0.47-ag") && text.contains("스레드: main"));
        eq("오류 줄이 들어감", true, text.contains("IllegalStateException"));
        eq("요약: 원인 + 우리 코드 위치", "원인: java.lang.IllegalStateException: The specified child already has a parent.\n"
                + "위치: com.hsh.mybrowser.ExtensionHub.flowFsCtrl(ExtensionHub.java:963)", CrashLog.Pure.summary(text));
        eq("버전 모름 → ?", true, CrashLog.Pure.format(t, "", null, "x").contains("버전: ?\n스레드: ?"));
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 2000; i++) big.append("\tat a.b.C.d(C.java:").append(i).append(")\n");
        String cut = CrashLog.Pure.format(t, "v", "main", "java.lang.OutOfMemoryError\n" + big);
        eq("너무 길면 잘라 둔다", true, cut.length() <= CrashLog.Pure.MAX + 10 && cut.endsWith("…(잘림)"));
        eq("우리 코드 위치가 없으면 원인만", "원인: java.lang.OutOfMemoryError", CrashLog.Pure.summary(cut));
        eq("null 요약", "원인: ?", CrashLog.Pure.summary(null));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
