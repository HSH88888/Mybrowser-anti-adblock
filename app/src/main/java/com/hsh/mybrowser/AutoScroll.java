package com.hsh.mybrowser;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * 자동 스크롤: 주소창 줄의 ⇊ 버튼 (누르면 켜기/끄기, 길게 누르면 속도 3단계).
 * 실제 스크롤은 assets/js/auto_scroll.js (`__mybAutoScroll(on, px/초)`) — 끝에서 2초 멈추면 맨 위로 갔다 다시.
 * - 켜짐 여부는 저장하지 않음(앱을 다시 열면 꺼짐). 지금 단계는 Prefs.AUTO_SCROLL_SPEED(0~2),
 *   세 단계의 실제 값은 Prefs.AUTO_SCROLL_SPEEDS("40,90,180", 고르기 창의 '속도 직접 정하기'에서 바꿈).
 * - 새 페이지마다(onPageFinished) 다시 넣음. 홈 화면으로 가면 끔(버튼도 숨김).
 * - 앱이 화면에서 사라지면(onPause) 멈추고 돌아오면 이어서. 켜져 있는 동안 화면 꺼짐 방지.
 * - SNS 영상 확대(video.lifted)·진짜 전체화면 영상(video.customView) 중에는 멈춤 → VideoControls가 refresh() 부름.
 */
final class AutoScroll implements Feature {
    final MainActivity a;

    AutoScroll(MainActivity a) {
        this.a = a;
    }

    /** 속도 처음 값 (CSS px/초). 실제 값은 speeds() — 사용자가 '속도 직접 정하기'로 바꿀 수 있음 */
    static final int[] SPEEDS = Pure.DEFAULTS;
    static final String[] NAMES = {"천천히", "중간", "빠르게"};

    boolean on = false;
    private boolean activityPaused = false;
    private ImageButton btn;
    /** '속도 직접 정하기' 창이 열려 있는 동안 고치는 중인 값 (바로 써 보기용, 저장 전). 닫혀 있으면 null */
    private int[] editing;

    // ------------------------------------------------------------------ 안드로이드 없이 도는 부분

    /**
     * 속도 저장값 읽기·쓰기, 슬라이더 칸 ↔ 값 (tests/AutoScrollCheck.java가 일반 자바로 돌림).
     * ※ 안드로이드 클래스를 넣지 말 것 (CLAUDE.md 함정: ClassFormatError)
     */
    static final class Pure {
        private Pure() {
        }

        static final int MIN = 10, MAX = 600;
        /** 처음 값 (천천히·중간·빠르게). ※ 바깥 클래스 것을 쓰면 테스트 때 바깥(안드로이드) 클래스까지 읽혀서 여기 둠 */
        static final int[] DEFAULTS = {40, 90, 180};

        /** "40,90,180" → {40,90,180}. 칸 수가 다르면 전부 처음 값, 숫자가 아니거나 범위 밖인 칸은 그 칸만 처음 값 */
        static int[] parse(String s) {
            int[] r = DEFAULTS.clone();
            if (s == null) return r;
            String[] parts = s.split(",", -1);
            if (parts.length != DEFAULTS.length) return r;
            for (int i = 0; i < parts.length; i++) {
                try {
                    int v = Integer.parseInt(parts[i].trim());
                    if (v >= MIN && v <= MAX) r[i] = v;
                } catch (NumberFormatException ignored) {
                }
            }
            return r;
        }

        static String format(int[] v) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < v.length; i++) {
                if (i > 0) b.append(',');
                b.append(v[i]);
            }
            return b.toString();
        }

        /** 슬라이더 칸: 10~100은 5씩, 100~300은 10씩, 300~600은 25씩 (작은 값일수록 촘촘히) */
        static int steps() {
            return 18 + 20 + 12 + 1; // 칸 수 (10,15,…,100 / 110,…,300 / 325,…,600)
        }

        static int valueAt(int pos) {
            if (pos <= 0) return MIN;
            if (pos <= 18) return MIN + pos * 5;          // 10..100
            if (pos <= 38) return 100 + (pos - 18) * 10;  // 110..300
            if (pos <= 50) return 300 + (pos - 38) * 25;  // 325..600
            return MAX;
        }

        /** 값에 가장 가까운 칸 */
        static int posOf(int v) {
            int best = 0;
            for (int p = 1; p < steps(); p++) {
                if (Math.abs(valueAt(p) - v) < Math.abs(valueAt(best) - v)) best = p;
            }
            return best;
        }

        /** 숫자만으로는 감이 안 와서 붙이는 대략적인 느낌 */
        static String feel(int v) {
            if (v <= 30) return "아주 천천히";
            if (v <= 70) return "읽으며 보기";
            if (v <= 130) return "보통";
            if (v <= 250) return "훑어보기";
            return "아주 빠르게";
        }
    }

    /** 세 단계의 실제 속도 (저장값, 망가졌으면 처음 값) */
    int[] speeds() {
        return Pure.parse(a.prefs.getString(Prefs.AUTO_SCROLL_SPEEDS, null));
    }

    /** 지금 내려갈 속도: 직접 정하기 창에서 고치는 중이면 그 값으로 바로 써 봄 */
    int currentSpeed() {
        int[] v = editing != null ? editing : speeds();
        return v[speedIndex()];
    }

    // ------------------------------------------------------------------ 버튼

    ImageButton buildTopButton() {
        btn = a.iconButton(R.drawable.ic_auto_scroll, a.color(R.color.on_surface_variant), v -> toggle());
        btn.setOnLongClickListener(v -> {
            showSpeedDialog();
            return true;
        });
        btn.setContentDescription("자동 스크롤");
        btn.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(a.dp(38), a.dp(38));
        lp.leftMargin = a.dp(2);
        btn.setLayoutParams(lp);
        updateButton();
        return btn;
    }

    /** 켜지면 옅은 강조색 동그라미 + 강조색 화살표 */
    @Override
    public void onThemeChanged() {
        updateButton();
    }

    /** 영상 확대·진짜 전체화면 중에는 멈추고, 끝나면 이어서 */
    @Override
    public void onVideoUiChanged() {
        refresh();
    }

    /** 상단 바의 ⇊ 자동 스크롤 — 홈과 주소창을 누른 동안에는 숨김, 켜지면 테마 강조색 + 옅은 원 */
    void updateButton() {
        if (btn == null) return;
        btn.setVisibility(MainActivity.isHome(a.currentUrl) || a.urlBar.hasFocus() ? View.GONE : View.VISIBLE);
        if (on) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(a.color(R.color.accent_soft));
            btn.setBackground(bg);
            btn.setColorFilter(a.accent());
        } else {
            TypedValue tv = new TypedValue();
            a.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
            btn.setBackgroundResource(tv.resourceId);
            btn.setColorFilter(a.color(R.color.on_surface_variant));
        }
    }

    int speedIndex() {
        int i = a.prefs.getInt(Prefs.AUTO_SCROLL_SPEED, 1);
        return i < 0 || i >= SPEEDS.length ? 1 : i;
    }

    void toggle() {
        if (MainActivity.isHome(a.currentUrl)) return;
        on = !on;
        refresh();
        a.toast(on ? "자동 스크롤: " + NAMES[speedIndex()] + " (길게 누르면 속도)" : "자동 스크롤 끔");
    }

    void showSpeedDialog() {
        int[] v = speeds();
        String[] items = new String[NAMES.length];
        for (int i = 0; i < items.length; i++) items[i] = NAMES[i] + " (" + v[i] + ")";
        new AlertDialog.Builder(a)
                .setTitle("자동 스크롤 속도")
                .setSingleChoiceItems(items, speedIndex(), (d, which) -> {
                    a.prefs.edit().putInt(Prefs.AUTO_SCROLL_SPEED, which).apply();
                    on = true; // 고르면 바로 켬
                    refresh();
                    a.toast("자동 스크롤: " + NAMES[which] + " (" + v[which] + ")");
                    d.dismiss();
                })
                .setNeutralButton("속도 직접 정하기", (d, w) -> showCustomSpeedDialog())
                .setNegativeButton("닫기", null)
                .show();
    }

    /**
     * 속도 직접 정하기: 세 단계마다 슬라이더. 켜져 있으면 움직이는 대로 바로 그 속도로 내려감(지금 단계).
     * 페이지가 보이게 아래쪽 창 + 옅은 어둡게. 저장 안 하고 닫으면 원래 값으로.
     */
    void showCustomSpeedDialog() {
        final int[] orig = speeds();
        editing = orig.clone();
        int cur = speedIndex();

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(22), a.dp(2), a.dp(22), a.dp(4));
        TextView hint = new TextView(a);
        hint.setText("켜져 있으면 지금 쓰는 단계(" + NAMES[cur] + ")는 움직이는 대로 바로 바뀌어요. 단위: 1초에 내려가는 거리");
        hint.setTextColor(a.color(R.color.on_surface_variant));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        box.addView(hint);

        final TextView[] labels = new TextView[NAMES.length];
        final SeekBar[] bars = new SeekBar[NAMES.length];
        ColorStateList tint = ColorStateList.valueOf(a.accent());
        for (int i = 0; i < NAMES.length; i++) {
            final int idx = i;
            labels[i] = new TextView(a);
            labels[i].setTextColor(a.color(R.color.on_surface));
            labels[i].setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            if (i == cur) labels[i].setTypeface(Typeface.DEFAULT_BOLD);
            labels[i].setPadding(0, a.dp(12), 0, 0);
            box.addView(labels[i]);
            bars[i] = new SeekBar(a);
            bars[i].setMax(Pure.steps() - 1);
            bars[i].setProgressTintList(tint);
            bars[i].setThumbTintList(tint);
            bars[i].setProgress(Pure.posOf(editing[i]));
            bars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                    if (editing == null) return;
                    editing[idx] = Pure.valueAt(p);
                    setSpeedLabel(labels[idx], idx, editing[idx], idx == speedIndex());
                    if (on && idx == speedIndex()) refresh(); // 바로 써 보기
                }

                @Override
                public void onStartTrackingTouch(SeekBar sb) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar sb) {
                }
            });
            box.addView(bars[i], new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(36)));
            setSpeedLabel(labels[i], i, editing[i], i == cur);
        }

        AlertDialog dlg = new AlertDialog.Builder(a)
                .setTitle("자동 스크롤 속도 직접 정하기")
                .setView(box)
                .setPositiveButton("저장", (d, w) -> {
                    int[] v = editing != null ? editing : orig;
                    a.prefs.edit().putString(Prefs.AUTO_SCROLL_SPEEDS, Pure.format(v)).apply();
                    a.toast("자동 스크롤 속도 저장: 천천히 " + v[0] + " · 중간 " + v[1] + " · 빠르게 " + v[2]);
                })
                .setNegativeButton("닫기", null)
                .setNeutralButton("처음대로", null) // 아래에서 창을 닫지 않게 다시 정함
                .create();
        dlg.setCanceledOnTouchOutside(false); // 페이지를 만지려다 고친 값을 잃지 않게
        dlg.setOnDismissListener(d -> {
            editing = null; // 저장했으면 저장값, 안 했으면 원래 값으로 돌아감
            if (on) refresh();
        });
        Window w = dlg.getWindow();
        if (w != null) {
            w.setGravity(Gravity.BOTTOM);
            w.setDimAmount(0.15f);
        }
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            for (int i = 0; i < NAMES.length; i++) bars[i].setProgress(Pure.posOf(SPEEDS[i]));
        });
    }

    private void setSpeedLabel(TextView t, int idx, int v, boolean current) {
        t.setText((current ? "▶ " : "") + NAMES[idx] + " · " + v + "  (" + Pure.feel(v) + ")");
    }

    // ------------------------------------------------------------------ 상태에 맞춰 켜고 끄기

    /** 지금 페이지에서 실제로 내려가야 하는지 */
    private boolean shouldRun() {
        return on && !activityPaused && !MainActivity.isHome(a.currentUrl)
                && !a.video.lifted && a.video.customView == null;
    }

    /** 켜짐·영상 확대·화면 상태가 바뀔 때마다 부름: 페이지 스크립트와 화면 꺼짐 방지를 맞춤 */
    void refresh() {
        updateButton();
        if (a.web == null) return;
        if (on && !activityPaused) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (shouldRun()) {
            // 스크립트는 두 번 넣어도 하나만 돎 (이미 있으면 속도만 바꿈)
            a.web.evaluateJavascript(Js.AUTO_SCROLL + "__mybAutoScroll(true," + currentSpeed() + ");", null);
        } else {
            a.web.evaluateJavascript("window.__mybAutoScroll&&__mybAutoScroll(false);", null);
        }
    }

    /** 주소가 바뀜 (onPageStarted·doUpdateVisitedHistory): 홈 화면이면 끄고 버튼 숨김 */
    @Override
    public void onUrlChanged(String url) {
        if (on && MainActivity.isHome(url)) {
            on = false;
            refresh();
        } else {
            updateButton();
        }
    }

    /** 새 페이지를 다 읽음: 켜져 있으면 스크립트를 다시 넣음 */
    @Override
    public void onPageFinished(String url) {
        if (on) refresh();
    }

    @Override
    public void onPause() {
        activityPaused = true;
        if (on) refresh();
    }

    @Override
    public void onResume() {
        activityPaused = false;
        if (on) refresh();
    }
}
