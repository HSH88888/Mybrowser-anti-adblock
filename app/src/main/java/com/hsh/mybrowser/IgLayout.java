package com.hsh.mybrowser;

import android.view.View;

/**
 * 인스타그램 화면 모양 고정 + 배율 되돌리기 (폴드에서 크기가 볼 때마다 달라지던 문제, #71).
 * - 웹 인스타그램은 폭 약 736px 이상이면 넓은 화면 모양으로 바뀌는데, 폴드 펼친 화면 폭(세로 약 750·가로 약 830 dp)이
 *   경계 근처라 펼칠 때·돌릴 때마다 모양·글자·사진 크기가 왔다 갔다 함 → 경계 이상이면 페이지 폭을 720으로 고정하고
 *   확대해서 채움 (assets/js/ig_fit.js). 앞화면은 그대로. 메뉴 '페이지 설정'에서 끌 수 있음 (Prefs.IG_FIT, 기본 켬).
 * - 웹뷰 폭(dp)은 앱이 알려 줌(web 폭 ÷ 밀도): 페이지 쪽에서는 폭을 고정하면 원래 폭을 알 수 없어서.
 *   폭이 바뀌면(폴드 접기·펴기·회전·분할 화면) 바로 다시 보냄 (onLayoutChange).
 * - 배율: 접기·펴기·인스타그램 안 이동 뒤 손가락 확대 배율이 남거나 저절로 작아진 채면 기본 배율로 되돌림 (인스타그램만).
 */
final class IgLayout implements Feature {
    final MainActivity a;

    IgLayout(MainActivity a) {
        this.a = a;
    }

    /** 폭·배율 계산 (tests/IgLayoutCheck.java). ※ 안드로이드 클래스 넣지 말 것 */
    static final class Pure {
        private Pure() {
        }

        static final int BREAK = 736, FIT = 720;

        /** 페이지가 볼 폭 (0 = device-width 그대로) */
        static int fitWidth(int widthDp, boolean on) {
            return on && widthDp >= BREAK ? FIT : 0;
        }

        /** 기본 배율 (폭 고정이면 화면 폭 ÷ 720, 아니면 1) */
        static float baseScale(int widthDp, boolean on) {
            int f = fitWidth(widthDp, on);
            return f > 0 ? widthDp / (float) f : 1f;
        }

        /** 지금 배율을 기본으로 되돌릴 배수 (3% 안이면 1 = 그대로) */
        static float resetFactor(float cur, float base) {
            if (!(cur > 0) || !(base > 0)) return 1f;
            float f = base / cur;
            if (f > 0.97f && f < 1.03f) return 1f;
            return Math.max(0.01f, Math.min(100f, f));
        }
    }

    private int sentW = -1;
    private boolean listening = false;

    /** 켜짐 (PC 버전으로 보기 중이면 사용자가 넓은 화면을 고른 것이라 안 함) */
    boolean on() {
        return a.prefs.getBoolean(Prefs.IG_FIT, true) && !Prefs.desktop(a.prefs);
    }

    boolean setting() {
        return a.prefs.getBoolean(Prefs.IG_FIT, true);
    }

    int widthDp() {
        float d = a.getResources().getDisplayMetrics().density;
        int w = a.web != null ? a.web.getWidth() : 0;
        return w > 0 ? Math.round(w / d) : a.getResources().getConfiguration().screenWidthDp;
    }

    private String call(int w) {
        return "__mybIgFit(" + w + "," + on() + "," + Pure.BREAK + "," + Pure.FIT + ");";
    }

    @Override
    public String pageScript(String url) {
        listen();
        if (!LinkRouter.isInstagram(url)) return "";
        sentW = widthDp();
        // 2.0.56: 돋보기 격자 1:1 칸 — 꺼져 있어도 넣어 두고 false로 부른다(메뉴에서 켜면 바로 적용)
        return Js.IG_FIT + call(sentW) + Js.IG_EXPLORE + "__mybIgExplore(" + exploreOn() + "," + exploreCover() + ");"
                + Js.IG_FULL + "__mybIgFull(" + fullOn() + ");";   // 2.0.66 영상 전체 보이기
    }

    /** 폭이 바뀌었거나 설정이 바뀜 → 지금 인스타그램 페이지에 다시 보내고 배율도 맞춤 */
    void push(boolean force) {
        if (a.web == null || !LinkRouter.isInstagram(a.currentUrl)) return;
        int w = widthDp();
        if (!force && w == sentW) return;
        sentW = w;
        a.web.evaluateJavascript(Js.IG_FIT + call(w), null);
        a.ui.postDelayed(this::resetZoom, 350);
    }

    private void listen() {
        if (listening || a.web == null) return;
        listening = true;
        a.web.addOnLayoutChangeListener((View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) -> {
            if (r - l != or - ol) push(false);
        });
    }

    /** 손가락 확대 배율이 남았거나 저절로 작아졌으면 기본 배율로 (인스타그램만) */
    @SuppressWarnings("deprecation")
    void resetZoom() {
        if (a.web == null || !LinkRouter.isInstagram(a.currentUrl)) return;
        float d = a.getResources().getDisplayMetrics().density;
        float cur = a.web.getScale() / d; // getScale = 페이지 배율 × 밀도
        float f = Pure.resetFactor(cur, Pure.baseScale(widthDp(), on()));
        if (f != 1f) a.web.zoomBy(f);
    }

    @Override
    public void onScreenChanged() {
        a.ui.postDelayed(() -> push(true), 300);
    }

    @Override
    public void onUrlChanged(String url) {
        if (LinkRouter.isInstagram(url)) a.ui.postDelayed(this::resetZoom, 400);
    }

    @Override
    public void onPageStarted(String url) {
        sentW = -1;
    }

    /** 돋보기 격자 1:1 칸 (2.0.56, 기본 켬) */
    boolean exploreOn() {
        return a.prefs.getBoolean(Prefs.IG_EXPLORE_FIT, true);
    }

    /** 메뉴 스위치 — 지금 인스타그램 페이지에도 바로 적용(새로고침 없음) */
    void toggleExplore() {
        boolean on = !exploreOn();
        a.prefs.edit().putBoolean(Prefs.IG_EXPLORE_FIT, on).apply();
        if (a.web != null && LinkRouter.isInstagram(a.currentUrl)) {
            a.web.evaluateJavascript(Js.IG_EXPLORE + "__mybIgExplore(" + on + "," + exploreCover() + ");", null);
        }
        a.toast(on ? "인스타 돋보기 사진을 1:1 칸에 통째로 보여 줘요" : "인스타 돋보기를 원래 모양으로 보여 줘요");
    }

    /** 돋보기 칸 채우기 — true = 꽉 채우기(기본, 2.0.69 사용자: 어떤 영상인지 알아보게) / false = 전체 보이기 */
    boolean exploreCover() {
        return a.prefs.getBoolean(Prefs.IG_EXPLORE_COVER, true);
    }

    void setExploreCover(boolean cover) {
        a.prefs.edit().putBoolean(Prefs.IG_EXPLORE_COVER, cover).apply();
        if (a.web != null && LinkRouter.isInstagram(a.currentUrl)) {
            a.web.evaluateJavascript(Js.IG_EXPLORE + "__mybIgExplore(" + exploreOn() + "," + cover + ");", null);
        }
    }

    /** 영상 전체 보이기 (2.0.66, 기본 켬 — 사용자: "인스타 기본은 전체를 다 보여주는 거였다") */
    boolean fullOn() {
        return a.prefs.getBoolean(Prefs.IG_FULL, true);
    }

    /** 메뉴 스위치 — 지금 인스타그램 페이지에도 바로 (새로고침 없음) */
    void toggleFull() {
        boolean on = !fullOn();
        a.prefs.edit().putBoolean(Prefs.IG_FULL, on).apply();
        if (a.web != null && LinkRouter.isInstagram(a.currentUrl)) {
            a.web.evaluateJavascript(Js.IG_FULL + "__mybIgFull(" + on + ");", null);
        }
        a.toast(on ? "인스타 영상을 자르지 않고 전체로 보여 줘요" : "인스타 영상을 칸에 꽉 채워요 (위아래가 잘릴 수 있어요)");
    }

    // ------------------------------------------------------------------ 주소창 인스타 설정 버튼·카드 (2.0.67)

    private android.widget.ImageButton topBtn;

    /** 주소창 ☆ 왼쪽 인스타 설정 버튼 — 인스타그램을 볼 때만 (사용자: "메뉴에서 못 찾겠다, 인스타에 들어가면 그 자리에") */
    android.view.View buildTopButton() {
        topBtn = a.iconButton(R.drawable.ic_tune, a.color(R.color.on_surface_variant), v -> showCard());
        topBtn.setContentDescription("인스타그램 설정");
        topBtn.setVisibility(android.view.View.GONE);
        return topBtn;
    }

    /** 보임/숨김 — 인스타그램이고 주소창을 누르지 않았을 때만 (BrowserBars.applyBarMode가 부름) */
    void updateTopButton(boolean focus) {
        if (topBtn == null) return;
        topBtn.setVisibility(!focus && LinkRouter.isInstagram(a.currentUrl)
                ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    /** 인스타그램 설정 카드 — 영상 보기 방식(전체 보이기 / 꽉 채우기) + 펼쳐도 휴대폰 모양 + 돋보기 1:1 */
    void showCard() {
        android.widget.LinearLayout card = SheetUi.card(a, 24);
        card.setPadding(a.dp(18), a.dp(18), a.dp(18), a.dp(12));
        android.widget.TextView title = new android.widget.TextView(a);
        title.setText("인스타그램 설정");
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(a.color(R.color.on_surface));
        card.addView(title);
        card.addView(SheetUi.section(a, "영상 보기", 0));
        final android.widget.TextView[] choice = new android.widget.TextView[2];
        String[] names = {"전체 보이기 (기본)", "꽉 채우기"};
        String[] subs = {"위아래를 자르지 않아요 · 남는 곳은 여백", "화면을 채워요 · 위아래가 잘릴 수 있어요"};
        final Runnable paint = () -> {
            boolean full = fullOn();
            for (int i = 0; i < 2; i++) {
                boolean on = (i == 0) == full;
                choice[i].setTextColor(on ? a.accent() : a.color(R.color.on_surface));
                choice[i].setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, on ? R.drawable.ic_check : 0, 0);
                if (on) choice[i].getCompoundDrawablesRelative()[2].mutate().setTint(a.accent());
            }
        };
        for (int i = 0; i < 2; i++) {
            final boolean wantFull = i == 0;
            android.widget.TextView t = new android.widget.TextView(a);
            t.setText(names[i] + "\n" + subs[i]);
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
            t.setLineSpacing(a.dp(2), 1f);
            t.setPadding(a.dp(4), a.dp(10), a.dp(4), a.dp(10));
            t.setClickable(true);
            t.setOnClickListener(v -> {
                if (fullOn() != wantFull) toggleFull();
                paint.run();
            });
            choice[i] = t;
            card.addView(t);
        }
        paint.run();
        card.addView(SheetUi.section(a, "화면", 0));
        card.addView(switchRow("펼쳐도 휴대폰 모양", this::setting, this::toggle));
        card.addView(switchRow("돋보기 1:1 칸", this::exploreOn, this::toggleExplore));
        // 2.0.69: 돋보기 칸 채우기 — 꽉 채우기(기본, 어떤 영상인지 알아보게) / 전체 보이기
        card.addView(SheetUi.section(a, "돋보기 칸 채우기", 0));
        choiceGroup(card, new String[]{"꽉 채우기 (기본)", "전체 보이기"},
                new String[]{"칸을 좌우까지 채워요 · 위아래가 살짝 잘려요", "사진 전체가 보여요 · 남는 곳은 여백"},
                this::exploreCover, this::setExploreCover);
        SheetUi.cardDialog(a, card).show();
    }

    /** 둘 중 하나 고르기 (첫째 = true) — 고른 쪽 강조색 + ✓ (2.0.69) */
    private void choiceGroup(android.widget.LinearLayout card, String[] names, String[] subs,
                             java.util.function.BooleanSupplier firstOn, java.util.function.Consumer<Boolean> setFirst) {
        final android.widget.TextView[] choice = new android.widget.TextView[2];
        final Runnable paint = () -> {
            boolean first = firstOn.getAsBoolean();
            for (int i = 0; i < 2; i++) {
                boolean on = (i == 0) == first;
                choice[i].setTextColor(on ? a.accent() : a.color(R.color.on_surface));
                choice[i].setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, on ? R.drawable.ic_check : 0, 0);
                if (on) choice[i].getCompoundDrawablesRelative()[2].mutate().setTint(a.accent());
            }
        };
        for (int i = 0; i < 2; i++) {
            final boolean wantFirst = i == 0;
            android.widget.TextView t = new android.widget.TextView(a);
            t.setText(names[i] + "\n" + subs[i]);
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
            t.setLineSpacing(a.dp(2), 1f);
            t.setPadding(a.dp(4), a.dp(10), a.dp(4), a.dp(10));
            t.setClickable(true);
            t.setOnClickListener(v -> {
                if (firstOn.getAsBoolean() != wantFirst) setFirst.accept(wantFirst);
                paint.run();
            });
            choice[i] = t;
            card.addView(t);
        }
        paint.run();
    }

    /** 켜고 끄는 줄 — 글자 + 스위치 (누르면 같은 설정 함수) */
    private android.view.View switchRow(String label, java.util.function.BooleanSupplier on, Runnable flip) {
        android.widget.Switch sw = new android.widget.Switch(a);
        sw.setText(label);
        sw.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
        sw.setTextColor(a.color(R.color.on_surface));
        sw.setThumbTintList(android.content.res.ColorStateList.valueOf(a.accent()));
        sw.setChecked(on.getAsBoolean());
        sw.setPadding(a.dp(4), a.dp(10), a.dp(4), a.dp(10));
        sw.setOnCheckedChangeListener((b, checked) -> {
            if (checked != on.getAsBoolean()) flip.run();
        });
        return sw;
    }

    void toggle() {
        boolean on = !setting();
        a.prefs.edit().putBoolean(Prefs.IG_FIT, on).apply();
        push(true);
        a.toast(on ? "인스타그램을 펼친 화면에서도 휴대폰 모양으로 보여 줘요" : "인스타그램이 화면 폭에 따라 모양을 정해요");
    }
}
