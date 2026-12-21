package com.hsh.mybrowser;

import java.util.ArrayList;
import java.util.List;

/**
 * 뒤로 가기 단계·순서(BackOrder) 확인 — 안드로이드 없이 돎 (1.0.130).
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 *
 * 확인하는 것: 단계 순서(PANEL → SCREEN) / 같은 단계 안에서는 features 목록 순서 / 망가진 단계 값은 PANEL /
 *             Feature의 기본 단계가 PANEL / 창이 열려 있으면 화면 모드보다 먼저 닫힌다(예전에는 전체화면이 먼저 빠져나왔다).
 */
public class BackOrderCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static void ok(String name, boolean good, String detail) {
        if (good) pass++;
        else fail++;
        System.out.println((good ? "  PASS " : "  FAIL ") + name + (good ? "" : "  → " + detail));
    }

    /** 뒤로 가기를 시험할 가짜 기능 — 이름, 단계, 처리 여부(열려 있는지)만 */
    static final class Stub implements Feature {
        final String name;
        final int stage;
        final boolean handles;

        Stub(String name, int stage, boolean handles) {
            this.name = name;
            this.stage = stage;
            this.handles = handles;
        }

        @Override
        public int backStage() {
            return stage;
        }

        @Override
        public boolean onBack() {
            return handles;
        }
    }

    /** handleBack과 같은 방식으로 물어 처음 처리한 기능 이름 (없으면 "") */
    static String firstHandled(List<Feature> features) {
        for (int i : BackOrder.order(features)) {
            if (features.get(i).onBack()) return ((Stub) features.get(i)).name;
        }
        return "";
    }

    static List<Feature> list(Feature... fs) {
        List<Feature> out = new ArrayList<>();
        for (Feature f : fs) out.add(f);
        return out;
    }

    static String order(List<Feature> fs) {
        StringBuilder b = new StringBuilder();
        for (int i : BackOrder.order(fs)) {
            if (b.length() > 0) b.append(',');
            b.append(((Stub) fs.get(i)).name);
        }
        return b.toString();
    }

    public static void main(String[] args) {
        System.out.println("뒤로 가기 단계·순서 (BackOrder) — 열린 창 먼저, 화면 모드 나중 (1.0.130)");

        // ---- 1) 단계 값·순서
        eq("1단계 = 열린 창·목록 (PANEL)", 0, BackOrder.PANEL);
        eq("2단계 = 화면 모드 (SCREEN)", 1, BackOrder.SCREEN);
        eq("묻는 순서 = PANEL → SCREEN", "0,1", BackOrder.STAGES[0] + "," + BackOrder.STAGES[1]);
        eq("단계 수는 둘", 2, BackOrder.STAGES.length);
        eq("indexOf(PANEL)", 0, BackOrder.indexOf(BackOrder.PANEL));
        eq("indexOf(SCREEN)", 1, BackOrder.indexOf(BackOrder.SCREEN));
        eq("모르는 단계의 indexOf = -1", -1, BackOrder.indexOf(7));
        eq("망가진 단계 값은 PANEL로 본다", BackOrder.PANEL, BackOrder.normalize(9));
        eq("정상 단계는 그대로", BackOrder.SCREEN, BackOrder.normalize(BackOrder.SCREEN));

        // ---- 2) Feature 기본 단계 = PANEL (onBack이 없는 기능이 순서를 흔들지 않게)
        Feature plain = new Feature() {
        };
        eq("Feature 기본 단계 = PANEL", BackOrder.PANEL, plain.backStage());
        ok("Feature 기본 onBack = false", !plain.onBack(), "true");

        // ---- 3) features 목록 순서는 같은 단계 안에서만 지킨다
        List<Feature> features = list(
                new Stub("video", BackOrder.SCREEN, true),      // 목록에서는 앞
                new Stub("reader", BackOrder.PANEL, false),      // 창 없음
                new Stub("translator", BackOrder.PANEL, true),   // 번역 창 열림
                new Stub("menu", BackOrder.PANEL, true),         // 더보기 카드 열림
                new Stub("voiceCmd", BackOrder.PANEL, true));    // 말 확인창 열림
        eq("묻는 순서: 창(목록 순서대로) → 화면 모드", "reader,translator,menu,voiceCmd,video", order(features));
        eq("셋 다 열려 있으면 목록에서 먼저 나오는 번역 창이 닫힌다", "translator", firstHandled(features));

        // ---- 4) 1.0.130 전의 사고: 전체화면(SCREEN) + 더보기 카드(PANEL)가 같이 열려 있을 때
        //      예전에는 features 목록 첫머리의 video가 먼저 처리해 ⛶·전체화면이 꺼지고 카드는 남았다.
        eq("⛶·전체화면 + 더보기 카드 = 카드부터 닫힌다", "menu", firstHandled(list(
                new Stub("video", BackOrder.SCREEN, true),
                new Stub("menu", BackOrder.PANEL, true))));
        eq("창이 다 닫혔으면 그때 전체화면이 빠져나온다", "video", firstHandled(list(
                new Stub("video", BackOrder.SCREEN, true),
                new Stub("menu", BackOrder.PANEL, false))));
        eq("아무것도 처리하지 않으면 빈 값 (주소창·웹 뒤로·종료로 넘어감)", "", firstHandled(list(
                new Stub("video", BackOrder.SCREEN, false),
                new Stub("menu", BackOrder.PANEL, false))));

        // ---- 5) 망가진 단계 값을 가진 기능도 목록에서 빠지지 않는다
        eq("모르는 단계(9)는 PANEL 자리로", "queer,video", order(list(
                new Stub("video", BackOrder.SCREEN, true),
                new Stub("queer", 9, true))));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
