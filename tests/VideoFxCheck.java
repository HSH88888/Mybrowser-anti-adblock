package com.hsh.mybrowser;

/**
 * 화질 색감 조절(VideoFx.Pure, 2.0.63 — 예전 화질 개선)의 저장값 읽기·쓰기 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 *
 * <p>칸: on · br(밝기) ct(대비) gm(감마) sa(채도) tp(색온도) tn(틴트) r g b · nz(노이즈) sp(선명도).
 * 예전 값(grain·sharp·color)만 있으면 노이즈·선명도·채도로 옮겨 읽는다. 720p 제한·가로줄·격자는 뺐다.
 */
public class VideoFxCheck {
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

    static int at(int[] v, String k) {
        return v[VideoFx.Pure.idx(k)];
    }

    public static void main(String[] args) {
        System.out.println("화질 색감 조절 설정 (2.0.63 · VideoFx.Pure)");
        int[] d = VideoFx.Pure.parse(null);
        yes("저장 안 했으면 모두 0 (꺼짐·그대로)", !VideoFx.Pure.active(d) && at(d, "gm") == 0 && at(d, "nz") == 0);
        eq("칸 12개 (on + 막대 11)", 12, VideoFx.Pure.KEYS.length);
        yes("720p 제한 칸은 없다", VideoFx.Pure.idx("max720") < 0);
        int[] v = VideoFx.Pure.parse("on=1;br=10;gm=-20;sa=-100;tp=50;nz=30");
        yes("읽기: 밝기 10·감마 −20·채도 −100·색온도 50·노이즈 30",
                at(v, "br") == 10 && at(v, "gm") == -20 && at(v, "sa") == -100 && at(v, "tp") == 50 && at(v, "nz") == 30);
        yes("켜짐 + 0 아닌 막대 → 적용 중", VideoFx.Pure.active(v));
        eq("쓰기·다시 읽기 그대로", VideoFx.Pure.format(v), VideoFx.Pure.format(VideoFx.Pure.parse(VideoFx.Pure.format(v))));
        int[] bad = VideoFx.Pure.parse("on=1;br=99;sa=-101;nz=-1;sp=abc;gm=50");
        yes("범위 밖·망가진 칸은 그 칸만 0", at(bad, "br") == 0 && at(bad, "sa") == 0 && at(bad, "nz") == 0
                && at(bad, "sp") == 0 && at(bad, "gm") == 50);
        int[] old = VideoFx.Pure.parse("on=1;grain=30;sharp=40;color=20;scan=10;grid=0;max720=1");
        yes("예전 값 옮기기: 그레인 30 → 노이즈 30, 선명하게 40 → 선명도 40, 색감 20 → 채도 20",
                at(old, "nz") == 30 && at(old, "sp") == 40 && at(old, "sa") == 20 && old[0] == 1);
        int[] mixed = VideoFx.Pure.parse("on=1;grain=30;nz=5");
        eq("새 칸이 하나라도 있으면 예전 값으로 덮지 않음", 5, at(mixed, "nz"));
        yes("켜져 있어도 막대가 모두 0이면 적용 안 함", !VideoFx.Pure.active(VideoFx.Pure.parse("on=1")));
        eq("자바스크립트 객체", "{on:1,br:10,ct:0,gm:-20,sa:-100,tp:50,tn:0,r:0,g:0,b:0,nz:30,sp:0}", VideoFx.Pure.toJs(v));
        eq("양쪽 칸은 + 붙임", "+10", VideoFx.Pure.label(VideoFx.Pure.idx("br"), 10));
        eq("노이즈는 + 안 붙임", "30", VideoFx.Pure.label(VideoFx.Pure.idx("nz"), 30));
        System.out.println("내 색감 저장 칸 (2.0.68)");
        String[] names = {"밤", null, "선명"};
        int[][] vals = {VideoFx.Pure.parse("on=1;br=-20;tp=30"), null, VideoFx.Pure.parse("on=1;ct=20;sp=40")};
        String saved = VideoFx.Pure.formatPresets(names, vals);
        String[] n2 = VideoFx.Pure.presetNames(saved);
        int[][] v2 = VideoFx.Pure.presetVals(saved);
        yes("저장·다시 읽기: 이름 3칸 (가운데 빈 칸)", "밤".equals(n2[0]) && n2[1] == null && "선명".equals(n2[2]));
        yes("저장·다시 읽기: 값", at(v2[0], "br") == -20 && at(v2[0], "tp") == 30 && v2[1] == null && at(v2[2], "sp") == 40);
        eq("첫 빈 칸 = 1번(가운데)", 1, VideoFx.Pure.firstEmpty(v2));
        yes("같은 막대 값이면 지금 쓰는 칸", VideoFx.Pure.same(v2[0], VideoFx.Pure.parse("on=0;br=-20;tp=30")));
        yes("하나라도 다르면 아님", !VideoFx.Pure.same(v2[0], VideoFx.Pure.parse("on=1;br=-20;tp=31")));
        eq("이름은 6자까지 · 구분 글자 빼기", "가나다라마바", VideoFx.Pure.cleanName(" 가나|다~라마바사 "));
        yes("빈 이름은 저장 안 됨", VideoFx.Pure.cleanName("  ") == null);
        yes("망가진 저장 글은 빈 칸으로", VideoFx.Pure.presetVals("~x|abc|")[0] == null && VideoFx.Pure.presetNames(null)[2] == null);
        yes("막대가 모두 0이면 저장할 것 없음", !VideoFx.Pure.anyMoved(VideoFx.Pure.parse("on=1")));
        simulateSaveButton();
        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }

    /**
     * 2.0.70 '저장하기' 버튼 시뮬레이션 — 창에서 일어나는 순서를 그대로 따라 하며 보일지(saveVisible)를 확인.
     * 버튼은 늘 붙어 있고 보이기만 바뀌므로, 여기서 판단이 맞고 예외가 없으면 붙였다 뗐다 하는 사고는 없다.
     */
    static void simulateSaveButton() {
        System.out.println("'저장하기' 버튼 시뮬레이션 (2.0.70)");
        int K = VideoFx.Pure.KEYS.length;
        String[] names = {"노이즈", null, null};
        int[][] vals = {VideoFx.Pure.parse("on=1;nz=20"), null, null};
        int[] v = VideoFx.Pure.parse("on=1");
        int last = VideoFx.Pure.matchSlot(vals, v);
        yes("① 창 열기(저장 칸과 다른 값) → 불러온 칸 없음 → 숨김", last == -1 && !VideoFx.Pure.saveVisible(last, vals, v));
        v[VideoFx.Pure.idx("br")] = 10;
        yes("② 칸 안 불러오고 막대만 → 숨김 (+로 새로 저장)", !VideoFx.Pure.saveVisible(last, vals, v));
        System.arraycopy(vals[0], 0, v, 0, K);
        last = 0;
        yes("③ '노이즈' 불러오기 → 같으니 숨김", !VideoFx.Pure.saveVisible(last, vals, v));
        v[VideoFx.Pure.idx("nz")] = 35;
        yes("④ 노이즈 35로 고침 → 보임", VideoFx.Pure.saveVisible(last, vals, v));
        v[VideoFx.Pure.idx("nz")] = 20;
        yes("⑤ 다시 20으로 되돌림 → 숨김", !VideoFx.Pure.saveVisible(last, vals, v));
        v[VideoFx.Pure.idx("nz")] = 35;
        vals[last] = v.clone();
        yes("⑥ 고치고 저장하기 → 같아져서 숨김", !VideoFx.Pure.saveVisible(last, vals, v));
        v[0] = 0;
        yes("⑦ 켜기 스위치만 끔 → 막대는 같으니 숨김", !VideoFx.Pure.saveVisible(last, vals, v));
        v[0] = 1;
        for (int i = 1; i < K; i++) v[i] = 0;
        yes("⑧ 처음대로(모두 0) → 불러온 칸과 다르니 보임", VideoFx.Pure.saveVisible(last, vals, v));
        vals[0] = null;
        names[0] = null;
        last = -1;
        yes("⑨ 그 칸 지우기 → 숨김", !VideoFx.Pure.saveVisible(last, vals, v));
        yes("⑩ 지운 칸 번호가 남아 있어도 숨김 (안전)", !VideoFx.Pure.saveVisible(0, vals, v));
        yes("⑪ 범위 밖 번호·빈 배열·null → 숨김, 예외 없음",
                !VideoFx.Pure.saveVisible(7, vals, v) && !VideoFx.Pure.saveVisible(-3, vals, v)
                        && !VideoFx.Pure.saveVisible(0, null, v) && !VideoFx.Pure.saveVisible(0, vals, null)
                        && !VideoFx.Pure.saveVisible(2, new int[1][], v));
        names = new String[]{"밤", "선명", null};
        vals = new int[][]{VideoFx.Pure.parse("on=1;br=-20"), VideoFx.Pure.parse("on=1;sp=40"), null};
        eq("⑫ + 로 이미 있는 이름 '선명' → 새 칸 대신 그 칸(1번)", 1, VideoFx.Pure.indexOfName(names, "선명"));
        eq("⑬ 창 열 때 지금 값이 '밤'과 같으면 '밤'을 불러온 칸으로", 0,
                VideoFx.Pure.matchSlot(vals, VideoFx.Pure.parse("on=0;br=-20")));

        // ⑮ 칸 강조는 누른 칸 하나만 (2.0.71 — 값이 같은 다른 칸이 켜지던 것)
        int[][] two = {VideoFx.Pure.parse("on=1;nz=20"), VideoFx.Pure.parse("on=1;nz=20"), null};
        int[] now = VideoFx.Pure.parse("on=1;nz=20");
        yes("⑮ 값이 같은 두 칸 중 누른 칸(1번)만 강조, 0번은 보통",
                VideoFx.Pure.slotState(1, 1, two, now) == VideoFx.Pure.SLOT_PICKED
                        && VideoFx.Pure.slotState(0, 1, two, now) == VideoFx.Pure.SLOT_PLAIN
                        && VideoFx.Pure.slotState(2, 1, two, now) == VideoFx.Pure.SLOT_EMPTY);
        now[VideoFx.Pure.idx("nz")] = 35;
        yes("⑯ 막대를 바꿔도 고른 칸은 강조 유지 + '•'(바뀜) 상태", VideoFx.Pure.slotState(1, 1, two, now) == VideoFx.Pure.SLOT_EDITED);
        yes("⑰ 고른 칸이 없으면 아무 칸도 강조 안 함", VideoFx.Pure.slotState(0, -1, two, now) == VideoFx.Pure.SLOT_PLAIN);
        yes("⑱ 이상한 번호·null도 예외 없이 빈 칸", VideoFx.Pure.slotState(9, 1, two, now) == VideoFx.Pure.SLOT_EMPTY
                && VideoFx.Pure.slotState(0, 0, null, now) == VideoFx.Pure.SLOT_EMPTY);

        // ⑭ 무작위 2만 번 — 불러오기·막대·저장·지우기·처음대로를 섞어도 판단이 정의대로이고 예외가 없다
        java.util.Random r = new java.util.Random(70);
        int[][] sv = new int[VideoFx.Pure.SLOTS][];
        int[] cur = VideoFx.Pure.parse("on=1");
        int ls = -1;
        boolean ok = true;
        try {
            for (int step = 0; step < 20000; step++) {
                int act = r.nextInt(6);
                int k = r.nextInt(VideoFx.Pure.SLOTS);
                if (act == 0 && sv[k] != null) {            // 불러오기
                    System.arraycopy(sv[k], 0, cur, 0, K);
                    ls = k;
                } else if (act == 1) {                       // 막대 하나 움직이기
                    int i = 1 + r.nextInt(K - 1);
                    cur[i] = VideoFx.Pure.clamp(i, VideoFx.Pure.MIN[i] + r.nextInt(VideoFx.Pure.MAX[i] - VideoFx.Pure.MIN[i] + 1));
                } else if (act == 2 && VideoFx.Pure.saveVisible(ls, sv, cur)) {   // 저장하기
                    sv[ls] = cur.clone();
                } else if (act == 3) {                       // + 로 저장
                    sv[k] = cur.clone();
                    ls = k;
                } else if (act == 4 && sv[k] != null) {      // 지우기
                    sv[k] = null;
                    if (ls == k) ls = -1;
                } else if (act == 5) {                       // 처음대로
                    for (int i = 1; i < K; i++) cur[i] = 0;
                }
                boolean want = ls >= 0 && sv[ls] != null && !VideoFx.Pure.same(sv[ls], cur);
                if (VideoFx.Pure.saveVisible(ls, sv, cur) != want) {
                    ok = false;
                    break;
                }
                // 저장한 바로 뒤에는 늘 숨김
                if (act == 2 && VideoFx.Pure.saveVisible(ls, sv, cur)) {
                    ok = false;
                    break;
                }
            }
        } catch (RuntimeException e) {
            ok = false;
        }
        yes("⑭ 무작위 2만 번 섞어도 보임/숨김이 정의대로·예외 없음", ok);
    }
}

