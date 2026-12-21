package com.hsh.mybrowser;

/**
 * ⛶ 제어창 화면 잠금 열쇠(FsLock.Pure) — 2.0.58.
 * 1초 누름, 잠긴 동안 열쇠에서 시작한 손가락만 통과, 열쇠 누름 판정. (2.0.60: 주소가 바뀌어도 유지 → sameVideo 삭제)
 * 안드로이드 없이 돎. 실행: bash tools/check_compile.sh
 */
public class FsLockCheck {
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
        System.out.println("⛶ 화면 잠금 열쇠 (2.0.58 · FsLock.Pure)");
        eq("잠그기·풀기 누름 = 1초 (사용자: 1초 이상)", 1000L, FsLock.Pure.HOLD_MS);
        yes("잠기면 화면 손가락은 막음", FsLock.Pure.blocks(true, false));
        yes("잠겨도 열쇠에서 시작한 손가락은 통과", !FsLock.Pure.blocks(true, true));
        yes("안 잠겼으면 아무것도 안 막음", !FsLock.Pure.blocks(false, false));
        yes("열쇠 안을 누름", FsLock.Pure.inside(110, 60, 100, 50, 38, 38));
        yes("열쇠 오른쪽 밖", !FsLock.Pure.inside(140, 60, 100, 50, 38, 38));
        yes("아직 그려지지 않은 열쇠(폭 0)는 안 눌림", !FsLock.Pure.inside(100, 50, 100, 50, 0, 0));
        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
