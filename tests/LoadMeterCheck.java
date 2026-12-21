package com.hsh.mybrowser;

/**
 * 📊 부하 표시 (2.0.74) — 보일 때·CPU 계산·글자. 안드로이드 없이 돎. 실행: bash tools/check_compile.sh
 */
public class LoadMeterCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("부하 표시 (2.0.74 · LoadMeter.Pure)");
        eq("켜짐 + 재생 + 앞 = 보임", true, LoadMeter.Pure.shown(true, true, true));
        eq("꺼짐이면 안 보임 (기본)", false, LoadMeter.Pure.shown(false, true, true));
        eq("멈춤이면 안 보임", false, LoadMeter.Pure.shown(true, false, true));
        eq("앱이 뒤면 안 보임 (백그라운드 재생 중 측정 안 함)", false, LoadMeter.Pure.shown(true, true, false));
        eq("1초에 코어 하나 다 씀 / 8코어 = 13%", 13, LoadMeter.Pure.cpuPercent(1000, 1000, 8));
        eq("0.5초 / 1코어 = 50%", 50, LoadMeter.Pure.cpuPercent(500, 1000, 1));
        eq("100% 넘지 않음", 100, LoadMeter.Pure.cpuPercent(9000, 1000, 2));
        eq("시간 0이면 0 (0으로 나누지 않음)", 0, LoadMeter.Pure.cpuPercent(10, 0, 8));
        eq("코어 0이면 0", 0, LoadMeter.Pure.cpuPercent(10, 1000, 0));
        eq("음수 CPU면 0", 0, LoadMeter.Pure.cpuPercent(-5, 1000, 8));
        eq("버린 프레임 처음 = 0", 0, LoadMeter.Pure.droppedDelta(-1, 40));
        eq("버린 프레임 증가분", 3, LoadMeter.Pure.droppedDelta(40, 43));
        eq("영상이 바뀌어 줄면 0", 0, LoadMeter.Pure.droppedDelta(43, 2));
        eq("GB 글자", "6.2/11.6GB", LoadMeter.Pure.gb(6657199308L, 12455405158L));
        eq("한 줄 전부", "CPU 12% · RAM 6.2/11.6GB · 앱 410MB · 끊김 0",
                LoadMeter.Pure.line(12, 6657199308L, 12455405158L, 429916160L, 0));
        eq("RAM 못 읽으면 그 칸만 빠짐", "CPU 3% · 앱 410MB · 끊김 2",
                LoadMeter.Pure.line(3, -1, -1, 429916160L, 2));
        eq("앱 메모리 못 읽으면 빠짐", "CPU 3% · 끊김 0", LoadMeter.Pure.line(3, -1, 0, -1, 0));
        eq("statm 둘째 값 = 상주 페이지", 104960L, LoadMeter.Pure.residentPages("3829120 104960 51234 1 0 260000 0"));
        eq("statm 이상하면 -1", -1L, LoadMeter.Pure.residentPages("x"));
        eq("statm 없음 -1", -1L, LoadMeter.Pure.residentPages(null));
        eq("statm 숫자 아님 -1", -1L, LoadMeter.Pure.residentPages("1 abc"));
        eq("1초 간격", 1000L, LoadMeter.Pure.TICK_MS);
        eq("끊김 식에 HTML 문자열 대입 없음", false, LoadMeter.Pure.DROPPED_JS.contains("innerHTML"));
        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
