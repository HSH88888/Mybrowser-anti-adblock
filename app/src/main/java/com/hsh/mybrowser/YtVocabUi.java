package com.hsh.mybrowser;

import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 유튜브 이중 자막 **단어장 · 단어 맞추기** 창 (2.0.40) — 확장 안의 독립 화면.
 *
 * <p>사용자 지시: "단어장은 확장으로 브라우저와 별개의 구조" — 저장은 `YtVocabStore`(별도 파일 `myb_ext_vocab`)가
 * 맡고, 이 클래스는 **보여 주기만** 한다. `ExtensionHub`가 들고 있으며 `더보기 › 확장 기능 › ⭐ 단어장`,
 * 자막 카드의 사전 아래 `⭐ 단어장`, 전체화면 사전 박스의 `⭐ 단어장`에서 열린다.
 *
 * <p>두 탭:
 * <ol>
 *   <li><b>단어장</b> — 담은 단어 목록: 단어 · 발음기호 · 한글 뜻 · 영영 풀이 해석 · `🔊` 발음 · `✕` 삭제</li>
 *   <li><b>맞추기</b> — 담은 단어로 복습. 4개 이상이면 4지select(영단어 → 한글 뜻 4개 중 고르기),
 *       4개 미만이면 카드 뒤집기(단어 → `뜻 보기`)로 자연스럽게 넘어간다. 맞힌 개수를 센다.</li>
 * </ol>
 */
final class YtVocabUi {

    static final float CARD_MAX_DP = 380f;
    private static final int TAB_LIST = 0;
    private static final int TAB_QUIZ = 1;

    final MainActivity a;
    private final YtVocabStore store;

    private Dialog dialog;
    private LinearLayout card;
    private ScrollView scroll;
    private LinearLayout body;
    private TextView tabList, tabQuiz;
    private TextView countLine;

    private int tab = TAB_LIST;

    // ---- 맞추기 상태
    private final Random rnd = new Random();
    private List<YtVocabStore.Pure.Item> quiz = new ArrayList<>();
    private int qi = 0;
    private int right = 0;
    private boolean answered = false;   // 이번 문제에 답했는지 (결과를 보여 준 뒤)
    private String picked = "";         // 고른 보기 (정답·오답 표시)
    private boolean revealed = false;   // 카드 뒤집기 모드에서 뜻을 폈는지

    YtVocabUi(MainActivity a, YtVocabStore store) {
        this.a = a;
        this.store = store;
    }

    boolean isOpen() {
        return dialog != null && dialog.isShowing();
    }

    void hide() {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        dialog = null;
        card = null;
        scroll = null;
        body = null;
        tabList = null;
        tabQuiz = null;
        countLine = null;
    }

    /** 0 = 단어장, 1 = 맞추기 */
    void show(int which) {
        if (isOpen()) {
            setTab(which == TAB_QUIZ ? TAB_QUIZ : TAB_LIST);
            return;
        }
        hide();
        tab = which == TAB_QUIZ ? TAB_QUIZ : TAB_LIST;
        card = SheetUi.card(a, 20);
        card.addView(SheetUi.heading(a, "⭐ 단어장", 17));
        countLine = SheetUi.caption(a, "");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = a.dp(4);
        clp.bottomMargin = a.dp(10);
        card.addView(countLine, clp);

        LinearLayout tabs = new LinearLayout(a);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabList = tabPill("단어장", TAB_LIST);
        tabQuiz = tabPill("맞추기", TAB_QUIZ);
        LinearLayout.LayoutParams t1 = new LinearLayout.LayoutParams(0, a.dp(40), 1f);
        t1.rightMargin = a.dp(4);
        LinearLayout.LayoutParams t2 = new LinearLayout.LayoutParams(0, a.dp(40), 1f);
        t2.leftMargin = a.dp(4);
        tabs.addView(tabList, t1);
        tabs.addView(tabQuiz, t2);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = a.dp(8);
        card.addView(tabs, tlp);

        body = SheetUi.body(a);
        scroll = SheetUi.scroll(a, body);
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog = SheetUi.cardDialog(a, card, CARD_MAX_DP);
        dialog.setOnDismissListener(d -> {
            dialog = null;
            card = null;
            scroll = null;
            body = null;
        });
        dialog.show();
        SheetUi.capCard(a, card, scroll);
        setTab(tab);
    }

    /** 폴드 접기·펴기·회전 — 카드 폭을 다시 잡는다 */
    void relayout() {
        if (!isOpen()) return;
        SheetUi.relayout(dialog, a, CARD_MAX_DP);
        SheetUi.capCard(a, card, scroll);
    }

    // ------------------------------------------------------------------ 탭

    private TextView tabPill(String label, final int which) {
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(v -> setTab(which));
        return t;
    }

    private void setTab(int which) {
        tab = which == TAB_QUIZ ? TAB_QUIZ : TAB_LIST;
        if (tab == TAB_QUIZ) {
            startQuiz();
        } else {
            quiz.clear();
        }
        paintTabs();
        render();
    }

    private void paintTabs() {
        if (tabList == null || tabQuiz == null) return;
        styleTab(tabList, tab == TAB_LIST);
        styleTab(tabQuiz, tab == TAB_QUIZ);
    }

    private void styleTab(TextView t, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(a.dp(14));
        if (on) {
            g.setColor(a.accent());
            t.setTextColor(a.onAccent());
        } else {
            g.setColor(a.color(R.color.surface_variant));
            t.setTextColor(a.color(R.color.on_surface_variant));
        }
        t.setBackground(g);
    }

    // ------------------------------------------------------------------ 그리기

    private void render() {
        if (body == null) return;
        body.removeAllViews();
        int n = store.count();
        if (countLine != null) {
            countLine.setText(n == 0
                    ? "자막의 단어를 눌러 ☆ 즐겨찾기 하면 여기 쌓여요"
                    : "담은 단어 " + n + "개 · 브라우저 설정과 따로 보관해요");
        }
        if (tab == TAB_QUIZ) renderQuiz();
        else renderList();
    }

    private void renderList() {
        List<YtVocabStore.Pure.Item> all = store.all();
        if (all.isEmpty()) {
            body.addView(note("아직 담은 단어가 없어요.\n자막에서 모르는 단어를 누르고 ☆ 즐겨찾기를 눌러 보세요."));
            return;
        }
        for (YtVocabStore.Pure.Item it : all) body.addView(itemRow(it));
    }

    /** 단어 한 줄 — 단어·발음기호 / 한글 뜻 / 영영 풀이 해석 + 🔊 · ✕ */
    private View itemRow(final YtVocabStore.Pure.Item it) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(12), a.dp(9), a.dp(8), a.dp(9));
        box.setBackground(SheetUi.round(a, a.color(R.color.surface_container), 14));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = a.dp(6);
        box.setLayoutParams(blp);

        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView w = new TextView(a);
        w.setText(it.word + (it.phonetic.isEmpty() ? "" : "  " + it.phonetic));
        w.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        w.setTextColor(a.accent());
        w.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(w);
        if (!it.ko.isEmpty()) {
            TextView ko = new TextView(a);
            ko.setText(it.ko);
            ko.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            ko.setTextColor(a.color(R.color.on_surface));
            ko.setPadding(0, a.dp(2), 0, 0);
            texts.addView(ko);
        }
        if (!it.enKo.isEmpty()) {
            TextView ek = new TextView(a);
            ek.setText("영영 뜻 해석: " + it.enKo);
            ek.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            ek.setTextColor(a.color(R.color.on_surface_variant));
            ek.setPadding(0, a.dp(2), 0, 0);
            texts.addView(ek);
        }
        top.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(smallButton("🔊", a.color(R.color.surface_variant),
                a.color(R.color.on_surface), v -> a.extensions.speak(it.word)));
        top.addView(smallButton("✕", a.color(R.color.surface_variant),
                a.color(R.color.error), v -> {
                    store.remove(it.word);
                    syncPage();
                    a.toast("단어장에서 뺐어요 · " + it.word);
                    render();
                }));
        box.addView(top);

        if (!it.en.isEmpty()) {
            TextView en = new TextView(a);
            en.setText(it.en);
            en.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            en.setTextColor(a.color(R.color.on_surface_variant));
            en.setPadding(0, a.dp(3), 0, 0);
            en.setMaxLines(3);
            box.addView(en);
        }
        return box;
    }

    // ------------------------------------------------------------------ 맞추기

    private void startQuiz() {
        quiz = YtVocabStore.Pure.quizOrder(store.all(), rnd);
        qi = 0;
        right = 0;
        answered = false;
        picked = "";
        revealed = false;
    }

    private void renderQuiz() {
        List<YtVocabStore.Pure.Item> all = store.all();
        if (all.isEmpty()) {
            body.addView(note("담은 단어가 없어 맞출 수 없어요.\n먼저 자막에서 단어를 ☆ 즐겨찾기 해 주세요."));
            return;
        }
        if (quiz.size() != all.size()) startQuiz();   // 단어장이 바뀌었으면 새로 섞는다
        if (qi >= quiz.size()) {
            body.addView(note("맞추기 끝!  " + right + "개 맞혔어요 (모두 " + quiz.size() + "문제)"));
            LinearLayout again = new LinearLayout(a);
            again.setOrientation(LinearLayout.HORIZONTAL);
            again.setPadding(0, a.dp(10), 0, 0);
            again.addView(sheetButton("다시 하기", a.accent(), a.onAccent(), v -> {
                startQuiz();
                render();
            }));
            body.addView(again);
            return;
        }
        final YtVocabStore.Pure.Item q = quiz.get(qi);

        TextView score = new TextView(a);
        score.setText("문제 " + (qi + 1) + " / " + quiz.size() + "   ·   맞힌 " + right);
        score.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        score.setTextColor(a.color(R.color.on_surface_variant));
        body.addView(score);

        TextView word = new TextView(a);
        word.setText(q.word);
        word.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
        word.setTypeface(Typeface.DEFAULT_BOLD);
        word.setTextColor(a.color(R.color.on_surface));
        word.setGravity(Gravity.CENTER);
        word.setPadding(0, a.dp(14), 0, q.phonetic.isEmpty() ? a.dp(14) : a.dp(2));
        body.addView(word);
        if (!q.phonetic.isEmpty()) {
            TextView ph = new TextView(a);
            ph.setText(q.phonetic);
            ph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            ph.setTextColor(a.color(R.color.on_surface_variant));
            ph.setGravity(Gravity.CENTER);
            ph.setPadding(0, 0, 0, a.dp(14));
            body.addView(ph);
        }

        final String[] choices = YtVocabStore.Pure.choices(all, q, rnd);
        if (choices == null) {
            renderFlip(q);   // 담은 단어가 4개 미만 — 카드 뒤집기
            return;
        }
        final String answer = YtVocabStore.Pure.meaningOf(q);
        for (final String c : choices) {
            boolean isRight = answered && c.equals(answer);
            boolean isPicked = answered && c.equals(picked);
            int bg = isRight ? a.accentSoft() : a.color(R.color.surface_variant);
            int fg = isRight ? a.accent() : (isPicked ? a.color(R.color.error) : a.color(R.color.on_surface));
            TextView b = sheetButton((isRight ? "✓ " : (isPicked ? "✕ " : "")) + c, bg, fg, null);
            b.setGravity(Gravity.CENTER_VERTICAL);
            b.setSingleLine(false);
            b.setPadding(a.dp(14), a.dp(10), a.dp(14), a.dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = a.dp(6);
            b.setLayoutParams(lp);
            if (isRight || isPicked) {
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(a.dp(14));
                g.setStroke(Math.max(1, a.dp(1)), isRight ? a.accent() : a.color(R.color.error));
                g.setColor(bg);
                b.setBackground(g);
            }
            if (!answered) b.setOnClickListener(v -> answerChoice(c, answer));
            body.addView(b);
        }
        if (answered) {
            TextView nx = sheetButton("다음 문제", a.accent(), a.onAccent(), v -> {
                qi++;
                answered = false;
                picked = "";
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, a.dp(44));
            lp.topMargin = a.dp(6);
            nx.setLayoutParams(lp);
            body.addView(nx);
        }
    }

    private void answerChoice(String choice, String answer) {
        if (answered) return;
        answered = true;
        picked = choice;
        if (choice.equals(answer)) right++;
        render();   // 정답·오답 표시와 '다음 문제'를 함께 다시 그린다
    }

    /** 담은 단어가 4개 미만일 때 — 단어를 보고 뜻을 확인하는 뒤집기 모드 */
    private void renderFlip(final YtVocabStore.Pure.Item q) {
        TextView hint = new TextView(a);
        hint.setText(revealed ? "뜻이에요. 맞혔으면 '알았어요', 아니면 '몰랐어요'를 눌러요."
                : "뜻이 떠오르나요? 카드를 눌러 확인해요.");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        hint.setTextColor(a.color(R.color.on_surface_variant));
        hint.setGravity(Gravity.CENTER);
        body.addView(hint);

        TextView face = sheetButton(revealed
                        ? (YtVocabStore.Pure.meaningOf(q).isEmpty() ? "뜻이 없어요" : YtVocabStore.Pure.meaningOf(q))
                        : "뜻 보기",
                a.color(R.color.accent_soft), a.accent(), null);
        face.setSingleLine(false);
        face.setPadding(a.dp(14), a.dp(16), a.dp(14), a.dp(16));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = a.dp(10);
        flp.bottomMargin = a.dp(8);
        face.setLayoutParams(flp);
        face.setOnClickListener(v -> {
            revealed = true;
            render();
        });
        body.addView(face);

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r1 = new LinearLayout.LayoutParams(0, a.dp(44), 1f);
        r1.rightMargin = a.dp(4);
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(0, a.dp(44), 1f);
        r2.leftMargin = a.dp(4);
        row.addView(sheetButton("몰랐어요", a.color(R.color.surface_variant),
                a.color(R.color.on_surface), v -> nextFlip(false)), r1);
        row.addView(sheetButton("알았어요", a.accent(), a.onAccent(), v -> nextFlip(true)), r2);
        body.addView(row);
    }

    private void nextFlip(boolean knew) {
        if (knew) right++;
        revealed = false;
        qi++;
        render();
    }

    // ------------------------------------------------------------------ 작은 도우미

    private TextView note(String text) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        t.setTextColor(a.color(R.color.on_surface_variant));
        t.setLineSpacing(a.dp(4), 1f);
        t.setPadding(a.dp(4), a.dp(18), a.dp(4), a.dp(18));
        return t;
    }

    private TextView smallButton(String label, int bg, int fg, View.OnClickListener click) {
        TextView b = new TextView(a);
        b.setText(label);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(fg);
        b.setBackground(SheetUi.round(a, bg, 12));
        b.setPadding(a.dp(9), a.dp(5), a.dp(9), a.dp(5));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = a.dp(5);
        b.setLayoutParams(lp);
        if (click != null) b.setOnClickListener(click);
        return b;
    }

    private TextView sheetButton(String label, int bg, int fg, View.OnClickListener click) {
        TextView b = SheetUi.button(a, label, bg, fg, click);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        b.setPadding(a.dp(12), a.dp(8), a.dp(12), a.dp(8));
        return b;
    }

    /** 단어장이 바뀌면 페이지(자막 색칠)에도 바로 알린다 — 저장된 단어 노란 표시가 즉시 풀린다 */
    private void syncPage() {
        if (a.extensions != null) a.extensions.pushVocabToPage();
    }
}
