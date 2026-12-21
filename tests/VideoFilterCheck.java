package com.hsh.mybrowser;

/**
 * 화질 필터(VideoFilter.Pure) — 2.0.61.
 * 이름·저장값 정리, 페이지 호출 글, 작은 그림용 색 행렬(CSS filter와 같은 W3C 식)이 맞는지.
 * 안드로이드 없이 돎. 실행: bash tools/check_compile.sh
 */
public class VideoFilterCheck {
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

    static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.01f;
    }

    /** 행렬을 색(0~255)에 걸어 본다 */
    static float[] apply(float[] m, float r, float g, float b) {
        float[] o = new float[3];
        for (int i = 0; i < 3; i++) o[i] = m[i * 5] * r + m[i * 5 + 1] * g + m[i * 5 + 2] * b + m[i * 5 + 3] * 255f + m[i * 5 + 4];
        return o;
    }

    public static void main(String[] args) {
        System.out.println("화질 필터 (2.0.61 · VideoFilter.Pure)");
        eq("필터는 원본 + 10가지 (2.0.62)", 11, VideoFilter.Pure.NAMES.length);
        eq("10 = 영화관 필름", "영화관 필름", VideoFilter.Pure.name(10));
        eq("9 = 깨끗한 흑백", "깨끗한 흑백", VideoFilter.Pure.name(9));
        eq("7 = 80년대 미국 영화 (아래에 더함, 앞 번호는 그대로)", "80년대 미국 영화", VideoFilter.Pure.name(7));
        eq("8 = 80년대 드라마", "80년대 드라마", VideoFilter.Pure.name(8));
        eq("1 = 80년대 비디오", "80년대 비디오", VideoFilter.Pure.name(1));
        eq("6 = 흑백", "흑백", VideoFilter.Pure.name(6));
        eq("모르는 저장값은 원본", 0, VideoFilter.Pure.clamp(99));
        eq("음수도 원본", 0, VideoFilter.Pure.clamp(-1));
        eq("원본이면 페이지에 넣을 것 없음", "", VideoFilter.Pure.call(0, 100));
        eq("페이지 호출 글 (번호, 강도)", "__mybFilter(2,60);", VideoFilter.Pure.call(2, 60));
        eq("강도는 150%까지", "__mybFilter(7,150);", VideoFilter.Pure.call(7, 400));
        eq("강도는 0% 아래로 안 감", 0, VideoFilter.Pure.clampK(-5));
        float[] id = VideoFilter.Pure.look(0);
        float[] w = apply(id, 200, 100, 50);
        yes("원본 그림 = 색 그대로", near(w[0], 200) && near(w[1], 100) && near(w[2], 50));
        float[] g = apply(VideoFilter.Pure.grayscale(1f), 200, 100, 50);
        yes("흑백 행렬은 세 색이 같아짐", near(g[0], g[1]) && near(g[1], g[2]));
        float[] c = apply(VideoFilter.Pure.contrast(1.25f), 128, 128, 128);
        yes("대비는 가운데 회색(128)을 그대로 둠", Math.abs(c[0] - 128f) < 0.7f);
        float[] h = apply(VideoFilter.Pure.hueRotate(0f), 200, 100, 50);
        yes("색상 돌리기 0도 = 그대로", near(h[0], 200) && near(h[1], 100) && near(h[2], 50));
        // 차례: 밝기 2배 → 대비 0 이면 모두 가운데 회색, 거꾸로면 밝기 2배된 회색(255 근처)
        float[] t1 = apply(VideoFilter.Pure.then(VideoFilter.Pure.brightness(2f), VideoFilter.Pure.contrast(0f)), 10, 20, 30);
        float[] t2 = apply(VideoFilter.Pure.then(VideoFilter.Pure.contrast(0f), VideoFilter.Pure.brightness(2f)), 10, 20, 30);
        yes("then은 CSS처럼 왼쪽 것을 먼저 건다 (밝기→대비 = 회색 127.5)", near(t1[0], 127.5f) && near(t1[2], 127.5f));
        yes("거꾸로(대비→밝기)는 255", near(t2[0], 255f));
        float[] bw = apply(VideoFilter.Pure.look(6), 200, 100, 50);
        yes("흑백 필터 그림 = 회색", near(bw[0], bw[1]) && near(bw[1], bw[2]));
        float[] cb = apply(VideoFilter.Pure.look(9), 200, 100, 50);
        yes("깨끗한 흑백 그림 = 회색", near(cb[0], cb[1]) && near(cb[1], cb[2]));
        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
