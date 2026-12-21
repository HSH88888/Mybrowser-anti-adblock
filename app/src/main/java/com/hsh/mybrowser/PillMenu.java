package com.hsh.mybrowser;

import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.function.IntConsumer;

/**
 * ⛶ 제어창 알약의 **선택 목록** — 비율 · 배속 · 화질이 모두 이 카드 하나를 쓴다 (1.0.130).
 *
 * <p>사용자 요청: `비율`·`배속` 알약이 누를 때마다 다음 값으로 **순환**해서, 원하는 값이 나올 때까지 여러 번
 * 눌러야 했다(값이 5개·9개). 화질 알약처럼 **목록이 내려와 한 번에 고르게** 셋을 같은 모양으로 맞췄다.
 *
 * <p>목록 카드는 `SheetUi`의 둥근 카드 + `cardChoice` 줄 그대로다(폭 `SheetUi.cardWidth` — 폴드 전면 344dp에서도
 * 안 잘림). 세 가지 부작용 방지가 이 파일에 모여 있다:
 * <ol>
 *   <li><b>3초 자동 숨김 멈춤</b> — 열려 있는 동안 `VideoControls.holdListForList()`로 제어창 숨김 타이머를
 *       멈추고, 항목을 고르거나 닫히면 `releaseListAfterList()`가 3초를 다시 센다.</li>
 *   <li><b>높이 제한·스크롤</b> — 목록이 길면(배속 9개·화질 9단계) 화면을 다 덮지 않게 화면 높이의
 *       {@link Pure#MAX_FRAC}(62%)까지만 쓰고 그 안에서 스크롤한다. 가로 화면·폴드 펼침처럼 세로가 짧아도
 *       제목·부제를 뺀 나머지만 목록에 주고, 최소 {@link Pure#MIN_DP}(120dp)는 남긴다.</li>
 *   <li><b>뒤로 가기</b> — 목록이 열려 있으면 `VideoControls.onBack()`이 전체화면·⛶를 닫지 않고
 *       `Pure.BACK_LIST`로 목록부터 닫는다(창 자체도 뒤로 가기에 닫힌다 — 어느 쪽이 와도 결과는 같다).</li>
 * </ol>
 *
 * <p>화면 도구라 기능(Feature)이 아니다 — `VideoControls`가 하나를 만들어 들고, `MainActivity`는 모른다(0줄).
 */
final class PillMenu {
    final MainActivity a;

    /** 목록이 열릴 때(제어창 숨김 타이머 멈춤)·닫힐 때(다시 시작) 할 일 — `VideoControls`가 넘긴다 */
    private final Runnable onOpen, onClose;

    private Dialog dialog;
    /** 닫힐 때 onClose를 부르지 않는다 (화면을 통째로 숨기는 중 — 다시 띄우면 안 됨) */
    private boolean silent;

    PillMenu(MainActivity a, Runnable onOpen, Runnable onClose) {
        this.a = a;
        this.onOpen = onOpen;
        this.onClose = onClose;
    }

    /** 지금 목록이 떠 있는가 (뒤로 가기 판단) */
    boolean open() {
        return dialog != null && dialog.isShowing();
    }

    /**
     * 고르기 목록을 띄운다. 항목을 누르면 창이 닫히고 `pick(자리번호)`가 불린 뒤(닫힘 → 3초 타이머 다시),
     * `labels[checked]`에 ✓가 붙는다.
     */
    void show(String title, String caption, String[] labels, int checked, final IntConsumer pick) {
        if (labels == null || labels.length == 0) return;
        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, title, 17));
        addCaption(card, caption);
        final Dialog[] holder = new Dialog[1];
        final int at = Pure.checkedIndex(checked, labels.length);
        LinearLayout body = SheetUi.body(a);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            LinearLayout r = SheetUi.cardChoice(a, labels[i], i == at, v -> {
                if (holder[0] != null) holder[0].dismiss();
                pick.accept(idx);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = a.dp(2);
            body.addView(r, lp);
        }
        ScrollView sc = SheetUi.scroll(a, body);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = a.dp(6);
        card.addView(sc, slp);
        Dialog d = SheetUi.cardDialog(a, card);
        holder[0] = d;
        open(d, card, sc);
    }

    /** 고를 것이 없을 때의 안내 카드 (유튜브가 아닌 사이트의 화질 — 알려 주기만) — [확인] 하나 */
    void showInfo(String title, String caption, String hint) {
        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, title, 17));
        addCaption(card, caption);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = a.dp(10);
        card.addView(SheetUi.askText(a, hint), hlp);
        final Dialog[] holder = new Dialog[1];
        LinearLayout row = new LinearLayout(a);
        row.addView(SheetUi.button(a, "확인", a.accent(), a.onAccent(), v -> {
            if (holder[0] != null) holder[0].dismiss();
        }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(SheetUi.BUTTON_H)));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = a.dp(18);
        card.addView(row, rlp);
        Dialog d = SheetUi.cardDialog(a, card);
        holder[0] = d;
        open(d, card, null);
    }

    /** 뒤로 가기·다른 알약을 누를 때 — 고르지 않고 닫는다 (닫힌 뒤 3초 타이머는 다시 시작) */
    void close() {
        if (dialog != null) {
            Dialog d = dialog;
            dialog = null;
            d.dismiss();
        }
    }

    /**
     * 조용히 닫는다 — 제어창을 통째로 숨기는 길(진입·나가기·화면 정리)에서 부른다.
     * 닫힌 뒤 `onClose`(3초 타이머 다시 시작)를 부르지 않아, 방금 숨긴 제어창이 다시 떠 보이지 않는다.
     */
    void closeQuietly() {
        if (dialog == null) return;
        silent = true;
        close();
    }

    private void addCaption(LinearLayout card, String caption) {
        if (caption == null || caption.isEmpty()) return;
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = a.dp(4);
        card.addView(SheetUi.caption(a, caption), clp);
    }

    /** 창을 띄우고, 목록이 있으면 높이를 제한한다 + 제어창 타이머를 멈춘다 */
    private void open(Dialog d, final LinearLayout card, final ScrollView list) {
        closeQuietly();
        dialog = d;
        d.setOnDismissListener(x -> {
            if (dialog == d) dialog = null;
            if (silent) {
                silent = false;
                return;
            }
            if (onClose != null) onClose.run();
        });
        if (onOpen != null) onOpen.run();   // 타이머부터 멈춘다 (띄우는 사이 제어창이 사라지지 않게)
        d.show();
        if (list != null) capHeight(card, list, 0);
    }

    /**
     * 목록 높이를 화면에 맞춰 제한한다 (1.0.130 — 폴드 전면·가로 화면에서도 잘리지 않고 스크롤).
     * 카드 높이는 `d.show()` 직후엔 아직 0일 수 있어 잠깐 뒤 몇 번 다시 잰다(`SheetUi.capCard`와 같은 방식).
     */
    private void capHeight(final LinearLayout card, final ScrollView list, final int tries) {
        card.post(() -> {
            if (card.getMeasuredHeight() == 0 && tries < 8) {
                card.postDelayed(() -> capHeight(card, list, tries + 1), 50);
                return;
            }
            int fixed = 0;
            for (int i = 0; i < card.getChildCount(); i++) {
                View c = card.getChildAt(i);
                if (c == list) continue;
                fixed += c.getMeasuredHeight();
                ViewGroup.LayoutParams lp = c.getLayoutParams();
                if (lp instanceof LinearLayout.LayoutParams) {
                    fixed += ((LinearLayout.LayoutParams) lp).topMargin
                            + ((LinearLayout.LayoutParams) lp).bottomMargin;
                }
            }
            int content = list.getChildCount() > 0 ? list.getChildAt(0).getMeasuredHeight() : 0;
            int screen = a.getResources().getDisplayMetrics().heightPixels;
            int want = Pure.listHeight(content, fixed, screen, a.dp(Pure.MIN_DP));
            ViewGroup.LayoutParams lp = list.getLayoutParams();
            if (lp.height != want) {
                lp.height = want;
                list.setLayoutParams(lp);
            }
        });
    }

    /** 안드로이드 없이 도는 판단 (`tests/PillMenuCheck.java`) */
    static final class Pure {
        private Pure() {
        }

        /** 목록이 쓸 수 있는 화면 높이의 비율 — 화면을 다 덮지 않아 영상·아래가 보이게 (1.0.130) */
        static final float MAX_FRAC = 0.62f;

        /** 세로가 아주 짧은 가로 화면에서도 이만큼은 보인다 (스크롤) */
        static final int MIN_DP = 120;

        /**
         * 목록 스크롤의 높이(px) — 내용이 작으면 내용만큼, 크면 (화면 높이 × {@link #MAX_FRAC} − 제목·부제·여백)까지.
         * 그 값이 {@code minPx}보다 작으면 {@code minPx} (가로 화면에서도 한 줄 이상은 보이게).
         * 아직 내용을 못 쟀으면({@code contentPx <= 0}) 쓸 수 있는 만큼.
         */
        static int listHeight(int contentPx, int fixedPx, int screenPx, int minPx) {
            int screen = Math.max(1, screenPx);
            int cap = (int) (screen * MAX_FRAC) - Math.max(0, fixedPx);
            if (cap < minPx) cap = minPx;
            if (contentPx <= 0) return cap;
            return Math.min(contentPx, cap);
        }

        /** ✓를 붙일 자리 — 저장값이 목록 밖이면 첫 줄 */
        static int checkedIndex(int checked, int count) {
            if (count <= 0) return 0;
            return checked < 0 || checked >= count ? 0 : checked;
        }
    }
}
