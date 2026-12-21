package com.hsh.mybrowser;

/**
 * ⛶ 제어창 소리·밝기 단추 계산(FsLevels.Pure) — 2.0.57.
 * 막대 위치 ↔ 볼륨 단계, 밝기 최저값, 처음 위치, 1줄에 들어가는지(폴드 전면 344dp).
 * 안드로이드 없이 돎. 실행: bash tools/check_compile.sh
 */
public class FsLevelsCheck {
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

    public static void main(String[] args) {
        System.out.println("⛶ 소리·밝기 단추 (2.0.57 · FsLevels.Pure)");
        eq("막대 맨 위 = 최대 볼륨 (15단계)", 15, FsLevels.Pure.volIndex(1f, 15));
        eq("막대 맨 아래 = 0", 0, FsLevels.Pure.volIndex(0f, 15));
        eq("가운데 = 반올림 8", 8, FsLevels.Pure.volIndex(0.5f, 15));
        eq("막대 밖(위)도 최대까지만", 15, FsLevels.Pure.volIndex(1.4f, 15));
        eq("막대 밖(아래)도 0까지만", 0, FsLevels.Pure.volIndex(-0.3f, 15));
        eq("최대 단계를 모르면 0", 0, FsLevels.Pure.volIndex(0.7f, 0));
        eq("볼륨 단계 → 막대 위치", 0.4f, FsLevels.Pure.volFrac(6, 15));
        eq("밝기 0으로 내려도 최저 2% (화면이 꺼진 것처럼 안 보이게)", FsLevels.Pure.MIN_BRIGHT, FsLevels.Pure.brightness(0f));
        eq("밝기 맨 위 = 1", 1f, FsLevels.Pure.brightness(1.2f));
        eq("이미 건 창 밝기에서 시작", 0.3f, FsLevels.Pure.startBrightness(0.3f, 200, 255));
        eq("안 걸었으면 폰 밝기에서 시작 (255 중 51 = 0.2)", 0.2f, FsLevels.Pure.startBrightness(-1f, 51, 255));
        eq("폰 밝기를 못 읽으면 가운데", 0.5f, FsLevels.Pure.startBrightness(-1f, -1, 255));
        eq("NaN은 0으로", 0f, FsLevels.Pure.clamp01(Float.NaN));
        eq("퍼센트", 60, FsLevels.Pure.percent(0.6f));
        // 폴드 전면 344dp: 1줄(비율·위치·회전·나가기) 약 314dp + 동그라미 셋(소리·밝기·열쇠, 2.0.58) 132dp → 한계 328dp 넘음 → 새 줄
        yes("전면 화면은 1줄에 안 들어가 새 줄로", !FsLevels.Pure.fitsRow(314, 132, 344 - 16));
        yes("펼친 화면(680dp)은 1줄 끝 (그림 자리)", FsLevels.Pure.fitsRow(314, 132, 680 - 16));
        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
