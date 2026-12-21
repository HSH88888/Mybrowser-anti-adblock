package com.hsh.mybrowser;

/**
 * 🎵 음장 효과 + 이퀄라이저 (2.0.75) — 이름·저장값·켜짐 판단·페이지 호출. 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh
 */
public class SoundFxCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("음장 효과 (2.0.75 · SoundFx.Pure)");
        eq("효과 7가지 (원음 포함)", 7, SoundFx.Pure.count());
        eq("0 = 원음", "원음", SoundFx.Pure.NAMES[0]);
        eq("이름·설명 수가 같음", SoundFx.Pure.NAMES.length, SoundFx.Pure.DESCS.length);
        eq("밴드 7개, 이름표도 7개", "7,7", SoundFx.Pure.FREQS.length + "," + SoundFx.Pure.FREQ_LABELS.length);
        eq("범위 밖 효과 번호는 원음", 0, SoundFx.Pure.clampPreset(9));
        eq("음수 효과 번호도 원음", 0, SoundFx.Pure.clampPreset(-1));
        eq("강도 자름", "0,100", SoundFx.Pure.clampK(-5) + "," + SoundFx.Pure.clampK(150));
        eq("EQ 읽기", "0,3,0,-2,0,0,1", SoundFx.Pure.formatEq(SoundFx.Pure.parseEq("0,3,0,-2,0,0,1")));
        eq("EQ 없음 = 전부 0", "0,0,0,0,0,0,0", SoundFx.Pure.formatEq(SoundFx.Pure.parseEq(null)));
        eq("EQ 모자라면 0으로 채움", "5,0,0,0,0,0,0", SoundFx.Pure.formatEq(SoundFx.Pure.parseEq("5")));
        eq("EQ 이상한 값은 0, 범위 밖은 자름", "0,12,-12,0,0,0,0",
                SoundFx.Pure.formatEq(SoundFx.Pure.parseEq("x,40,-99")));
        int[] flat = new int[7];
        int[] some = {0, 0, 0, 3, 0, 0, 0};
        eq("기본(원음·EQ 0) = 꺼짐", false, SoundFx.Pure.active(0, 60, flat));
        eq("효과 + 강도 = 켜짐", true, SoundFx.Pure.active(2, 60, flat));
        eq("효과여도 강도 0이면 꺼짐", false, SoundFx.Pure.active(2, 0, flat));
        eq("원음이어도 EQ가 있으면 켜짐", true, SoundFx.Pure.active(0, 0, some));
        eq("페이지 호출", "__mybSoundFx(3,60,[0,0,0,3,0,0,0]);", SoundFx.Pure.call(3, 60, some));
        eq("호출도 범위를 자름", "__mybSoundFx(0,100,[0,0,0,0,0,0,0]);", SoundFx.Pure.call(42, 500, null));
        eq("끄기는 스크립트가 있을 때만", true, SoundFx.Pure.OFF_JS.startsWith("if(window.__mybSoundFx)"));
        eq("dB 글자", "+3dB,0,-12dB", SoundFx.Pure.dbLabel(3) + "," + SoundFx.Pure.dbLabel(0) + "," + SoundFx.Pure.dbLabel(-12));
        eq("메뉴 값: 꺼짐 = 없음", null, SoundFx.Pure.shortValue(0, 60, flat));
        eq("메뉴 값: 효과만", "콘서트홀", SoundFx.Pure.shortValue(2, 60, flat));
        eq("메뉴 값: EQ만", "EQ", SoundFx.Pure.shortValue(0, 60, some));
        eq("메뉴 값: 둘 다", "영화관+EQ", SoundFx.Pure.shortValue(1, 60, some));
        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
