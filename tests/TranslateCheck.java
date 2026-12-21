package com.hsh.mybrowser;

/**
 * 文 번역의 '해석 요청 문구'(Translate.Pure) 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh
 */
public class TranslateCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 [" + want + "], 실제 [" + got + "]"));
    }

    public static void main(String[] args) {
        System.out.println("文 해석 요청 문구 (Translate.Pure)");
        String s = "Hello world.";
        // 바꾸기 전 문구 (예전 prompt() 그대로) — 저장 안 했으면 글자 하나까지 같아야 함
        String tail = "어려운 단어나 표현이 있으면 짧게 설명해 줘:\n\n";
        eq("저장 안 함: 외국어(영어) 예전과 같음",
                "다음 영어 문장을 자연스러운 한국어로 해석해 주고, " + tail + s,
                Translate.Pure.build(Translate.Pure.phrase(null, Translate.Pure.DEFAULT_FOREIGN), "영어", s));
        eq("저장 안 함: 외국어(일본어) 예전과 같음",
                "다음 일본어 문장을 자연스러운 한국어로 해석해 주고, " + tail + s,
                Translate.Pure.build(Translate.Pure.phrase(null, Translate.Pure.DEFAULT_FOREIGN), "일본어", s));
        eq("저장 안 함: 한국어→영어 예전과 같음",
                "다음 한국어 문장을 자연스러운 영어로 번역해 주고, 영어 표현 중 " + tail + "안녕하세요.",
                Translate.Pure.build(Translate.Pure.phrase(null, Translate.Pure.DEFAULT_KO), "한국어", "안녕하세요."));
        eq("저장 안 함: 선택한 글 예전과 같음",
                "다음 글을 번역해 줘. 한국어면 자연스러운 영어로, 다른 언어면 자연스러운 한국어로 옮기고, " + tail + s,
                Translate.Pure.build(Translate.Pure.phrase(null, Translate.Pure.DEFAULT_ANY), null, s));
        eq("{언어} 여러 번 나와도 다 바꿈", "프랑스어 문장을 풀어 줘. 프랑스어 문법도:\n\n" + s,
                Translate.Pure.build("{언어} 문장을 풀어 줘. {언어} 문법도:", "프랑스어", s));
        eq("{언어} 없어도 됨", "뜻만 알려 줘\n\n" + s, Translate.Pure.build("뜻만 알려 줘", "영어", s));
        eq("언어 모름이면 {언어} 자리 지움 (빈칸 하나로)", "다음 문장 해석:\n\n" + s,
                Translate.Pure.build("다음 {언어} 문장 해석:", null, s));
        eq("빈 문구 = 문장만", s, Translate.Pure.build("", "영어", s));
        eq("공백뿐인 문구 = 문장만", s, Translate.Pure.build("  \n ", "영어", s));
        eq("저장값 빈 값 → 문장만 (기본 문구로 안 돌아감)", "", Translate.Pure.phrase("", Translate.Pure.DEFAULT_KO));
        eq("저장값 앞뒤 공백 정리, 가운데 줄바꿈 그대로", "줄1\n줄2", Translate.Pure.phrase("  줄1\n줄2 \n", "x"));
        eq("저장: 기본 문구와 같으면 지움(null)", null,
                Translate.Pure.toSave(" " + Translate.Pure.DEFAULT_FOREIGN + "\n", Translate.Pure.DEFAULT_FOREIGN));
        eq("저장: 다르면 그 값", "해석해 줘:", Translate.Pure.toSave("해석해 줘: ", Translate.Pure.DEFAULT_FOREIGN));
        eq("저장: 비우면 빈 값으로 저장", "", Translate.Pure.toSave("   ", Translate.Pure.DEFAULT_FOREIGN));
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 700; i++) big.append('가');
        eq("저장: 500자까지", 500, Translate.Pure.toSave(big.toString(), "x").length());
        eq("기본 문구 1에 {언어} 자리 있음", true, Translate.Pure.DEFAULT_FOREIGN.contains(Translate.Pure.LANG_MARK));

        // ---- 아래 창 높이 — 손잡이 끌기 (1.0.108)
        int h = 2000, min = Math.round(h * Translate.Pure.MIN_FRAC), max = Math.round(h * Translate.Pure.MAX_FRAC);
        eq("처음 높이는 45%", 900, Math.round(h * Translate.Pure.DEFAULT_FRAC));
        eq("끌기: 위로 끌면 높아짐", 1200, Translate.Pure.dragHeight(1200, h, 200));
        eq("끌기: 90%가 최대", max, Translate.Pure.dragHeight(max + 500, h, 200));
        eq("끌기: 아래로는 최소 높이까지만", 200, Translate.Pure.dragHeight(50, h, 200));
        eq("손 뗌: 25%보다 작으면 25%로", min, Translate.Pure.settleHeight(300, h));
        eq("손 뗌: 그 사이면 그대로", 1100, Translate.Pure.settleHeight(1100, h));
        eq("손 뗌: 90%보다 크면 90%로", max, Translate.Pure.settleHeight(1990, h));
        eq("22% 이하로 내리면 닫음", true, Translate.Pure.closeOnRelease(440, h, 0f));
        eq("22%보다 크면 안 닫음", false, Translate.Pure.closeOnRelease(441, h, 0f));
        eq("아래로 빠르게 튕겨도 닫음 (900px/s)", true, Translate.Pure.closeOnRelease(1000, h, 900f));
        eq("위로 튕기거나 천천히면 안 닫음", false, Translate.Pure.closeOnRelease(1000, h, -1200f));
        eq("손잡이 막대 36×4dp · 창 모서리 20dp", true,
                Translate.Pure.GRIP_W_DP == 36 && Translate.Pure.GRIP_H_DP == 4 && Translate.Pure.CORNER_DP == 20);
        System.out.println(pass + "/" + (pass + fail) + " 통과");
        System.exit(fail == 0 ? 0 : 1);
    }
}
