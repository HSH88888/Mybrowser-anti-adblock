package com.hsh.mybrowser;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * 🎵 음장 효과 + 7밴드 이퀄라이저 (2.0.75, 사용자 요청).
 * 효과: 원음 · 영화관 · 콘서트홀 · 저음 강조 · 목소리 또렷 · 3D 넓게 · 밤 모드 (효과마다 강도), 맨 아래 이퀄라이저 7밴드(±12dB).
 * 끄기 전까지 유지, 기본 원음(꺼짐). 페이지 쪽은 assets/js/sound_fx.js — 공유 소리 통로(audio_hub.js)의 끼움 자리에 들어간다.
 *
 * <p><b>떼어 내기 쉬운 구조 (사용자 요청 "문제가 되면 뺄 수 있게, 구조에 영향 없이"):</b> 음장 효과는 이 파일 + sound_fx.js +
 * tests/SoundFxCheck.java·test_sound_fx + docs/features/sound-fx.md 에만 있다. 빼려면 이것들과 아래 연결 자리만 지우면 된다
 * (MainActivity 필드·features 한 줄, Js.SOUND_FX 한 줄, VideoControls 알약 한 줄, MenuGrid·MenuDialogs 칸·줄·case).
 * 소리 통로(audio_hub.js)는 남겨 둔다 — 음장이 없으면 그냥 통과라 싱크 조절이 그대로 쓴다.
 */
final class SoundFx implements Feature {
    final MainActivity a;
    private TextView pill;
    private Dialog dlg;

    SoundFx(MainActivity a) {
        this.a = a;
    }

    // ------------------------------------------------------------------ 안드로이드 없이 도는 부분

    /** 이름·값 읽고 쓰기·페이지에 보낼 식 (tests/SoundFxCheck.java). ※ 안드로이드 클래스 넣지 말 것 */
    static final class Pure {
        private Pure() {
        }

        /** 효과 이름 — 번호 = 저장값이라 순서를 바꾸지 말 것 (새 효과는 끝에, sound_fx.js의 번호와 같이) */
        static final String[] NAMES = {"원음", "영화관", "콘서트홀", "저음 강조", "목소리 또렷", "3D 넓게", "밤 모드"};
        /** 효과 한 줄 설명 */
        static final String[] DESCS = {
                "효과 없음",
                "넓은 공간감 + 묵직한 저음",
                "큰 공연장 잔향",
                "낮은 소리를 크게",
                "대사·강의가 또렷하게",
                "좌우로 넓게 퍼짐",
                "큰 소리는 줄이고 작은 소리는 키움"};
        /** 이퀄라이저 밴드 (Hz) — sound_fx.js FREQS와 같음 */
        static final int[] FREQS = {60, 150, 400, 1000, 2400, 6000, 15000};
        static final String[] FREQ_LABELS = {"60", "150", "400", "1k", "2.4k", "6k", "15k"};
        static final int EQ_MIN = -12, EQ_MAX = 12;
        /** 효과를 처음 고를 때 강도 */
        static final int DEFAULT_K = 60;

        static int count() {
            return NAMES.length;
        }

        static int clampPreset(int p) {
            return p >= 0 && p < NAMES.length ? p : 0;
        }

        static int clampK(int k) {
            return Math.max(0, Math.min(100, k));
        }

        /** "0,3,0,-2,0,0,1" → 7칸 (모자라면 0, 이상한 값은 0, 범위 밖은 자름) */
        static int[] parseEq(String s) {
            int[] out = new int[FREQS.length];
            if (s == null || s.isEmpty()) return out;
            String[] p = s.split(",");
            for (int i = 0; i < out.length && i < p.length; i++) {
                try {
                    out[i] = Math.max(EQ_MIN, Math.min(EQ_MAX, Integer.parseInt(p[i].trim())));
                } catch (NumberFormatException e) {
                    out[i] = 0;
                }
            }
            return out;
        }

        static String formatEq(int[] eq) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < FREQS.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(eq != null && i < eq.length ? eq[i] : 0);
            }
            return sb.toString();
        }

        static boolean eqFlat(int[] eq) {
            if (eq == null) return true;
            for (int v : eq) if (v != 0) return false;
            return true;
        }

        /** 켜져 있는지 — 효과(강도 > 0)가 있거나 이퀄라이저가 0이 아님 (sound_fx.js active()와 같음) */
        static boolean active(int p, int k, int[] eq) {
            return (clampPreset(p) > 0 && clampK(k) > 0) || !eqFlat(eq);
        }

        /** 페이지에 보낼 호출 */
        static String call(int p, int k, int[] eq) {
            return "__mybSoundFx(" + clampPreset(p) + "," + clampK(k) + ",[" + formatEq(eq) + "]);";
        }

        /** 끌 때 보낼 식 — 스크립트가 있을 때만 */
        static final String OFF_JS = "if(window.__mybSoundFx)__mybSoundFx(0,0,[0,0,0,0,0,0,0]);";

        /** "+3dB" · "0" · "-12dB" */
        static String dbLabel(int v) {
            if (v == 0) return "0";
            return (v > 0 ? "+" : "") + v + "dB";
        }

        /** 메뉴 칸 아래 값 — 꺼짐이면 null */
        static String shortValue(int p, int k, int[] eq) {
            if (!active(p, k, eq)) return null;
            boolean fx = clampPreset(p) > 0 && clampK(k) > 0;
            if (fx && !eqFlat(eq)) return NAMES[clampPreset(p)] + "+EQ";
            return fx ? NAMES[clampPreset(p)] : "EQ";
        }
    }

    // ------------------------------------------------------------------ 저장값

    int preset() {
        return Pure.clampPreset(a.prefs.getInt(Prefs.SOUND_FX, 0));
    }

    int strength(int p) {
        return Pure.clampK(a.prefs.getInt(Prefs.SOUND_FX_K + p, Pure.DEFAULT_K));
    }

    int[] eq() {
        return Pure.parseEq(a.prefs.getString(Prefs.SOUND_FX_EQ, null));
    }

    boolean isOn() {
        int p = preset();
        return Pure.active(p, strength(p), eq());
    }

    String shortValue() {
        int p = preset();
        return Pure.shortValue(p, strength(p), eq());
    }

    /** 지금 페이지에 바로 (꺼짐이면 스크립트가 있을 때만 끔) */
    private void push() {
        if (a.web == null || MainActivity.isHome(a.currentUrl)) return;
        int p = preset();
        int k = strength(p);
        int[] e = eq();
        if (Pure.active(p, k, e)) {
            // 공유 통로 먼저 (두 번 넣어도 하나만 돎 — 싱크 조절이 이미 넣었어도 괜찮다)
            a.web.evaluateJavascript("if(!window.__mybSoundFx){" + Js.AUDIO_HUB + Js.SOUND_FX + "}"
                    + Pure.call(p, k, e), null);
        } else {
            a.web.evaluateJavascript(Pure.OFF_JS, null);
        }
        refreshPill();
    }

    // ------------------------------------------------------------------ 알림

    @Override
    public String pageScript(String url) {
        if (MainActivity.isHome(url)) return "";
        int p = preset();
        int k = strength(p);
        int[] e = eq();
        // 꺼져 있으면 아무것도 넣지 않는다 (기본 — 영상 소리에 전혀 개입하지 않음)
        return Pure.active(p, k, e) ? Js.AUDIO_HUB + Js.SOUND_FX + Pure.call(p, k, e) : "";
    }

    @Override
    public void onScreenChanged() {
        fitWidth();
    }

    // ------------------------------------------------------------------ 제어창 알약

    /** 제어창 2줄 `음장` 알약 — 색감 옆, 켜져 있으면 파란 글자 */
    TextView buildPill() {
        pill = a.video.pill("음장");
        pill.setOnClickListener(x -> {
            a.video.holdListForList();   // 고르는 동안 제어창 3초 숨김 멈춤 (색감·필터와 같은 길)
            showDialog(true);
        });
        refreshPill();
        return pill;
    }

    void refreshPill() {
        if (pill == null) return;
        pill.setTextColor(isOn() ? 0xFF8AB4F8 : Color.WHITE);
        pill.setContentDescription("음장 효과: " + (isOn() ? "켬" : "꺼짐"));
    }

    // ------------------------------------------------------------------ 창

    void showDialog() {
        showDialog(false);
    }

    /** 막대 영역 높이 — 막대 3줄쯤, 나머지는 밀어서 (색감 창과 같음) */
    private static final int LIST_DP = 150;

    /**
     * 음장 효과 창 — 색감 창처럼 **화면 아래 낮은 띠**, 뒤를 어둡게 하지 않음(영상을 보며 듣고 고름).
     * 머리 = 제목, 효과 칩 한 줄(옆으로 밀기), 가운데 스크롤 = 강도 + 이퀄라이저 7밴드, 아래 = [EQ 처음대로] [끄기] [닫기].
     * 움직이는 대로 바로 적용·저장. 창은 한 번 만들고 값만 바꾼다(뷰를 붙였다 떼지 않음).
     */
    void showDialog(boolean fromControls) {
        if (dlg != null) return;
        if (MainActivity.isHome(a.currentUrl)) {
            a.toast("영상이 있는 사이트에서 써 보세요 (설정은 지금 바꿔도 돼요)");
        }
        ColorStateList tint = ColorStateList.valueOf(a.accent());
        final int[] e = eq();
        final int[] cur = {preset()};

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.color(R.color.surface));
        float r = a.dp(20);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        bg.setStroke(Math.max(1, a.dp(1)), a.color(R.color.outline));
        card.setBackground(bg);
        card.setPadding(a.dp(16), a.dp(8), a.dp(16), a.dp(6));

        TextView title = new TextView(a);
        title.setText("🎵 음장 효과");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(a.color(R.color.on_surface));
        card.addView(title);
        final TextView desc = new TextView(a);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        desc.setTextColor(a.color(R.color.on_surface_variant));
        card.addView(desc);

        // 효과 칩 한 줄 (좁은 화면에서는 옆으로 밀기)
        LinearLayout chips = new LinearLayout(a);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] chip = new TextView[Pure.count()];
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hl.topMargin = a.dp(6);
        hl.bottomMargin = a.dp(4);
        card.addView(hs, hl);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, a.dp(4));

        // 강도
        final boolean[] quiet = {false};
        final SeekBar kBar = new SeekBar(a);
        final TextView kVal = valueText();
        LinearLayout kRow = barRow("강도", kBar, kVal, tint, 100);
        box.addView(kRow);

        // 이퀄라이저 7밴드
        TextView st = new TextView(a);
        st.setText("이퀄라이저");
        st.setTextColor(a.accent());
        st.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        st.setTypeface(Typeface.DEFAULT_BOLD);
        st.setPadding(0, a.dp(8), 0, 0);
        box.addView(st);
        final SeekBar[] bars = new SeekBar[Pure.FREQS.length];
        final TextView[] vals = new TextView[Pure.FREQS.length];
        for (int i = 0; i < Pure.FREQS.length; i++) {
            final int idx = i;
            bars[i] = new SeekBar(a);
            vals[i] = valueText();
            box.addView(barRow(Pure.FREQ_LABELS[i] + "Hz", bars[i], vals[i], tint, Pure.EQ_MAX - Pure.EQ_MIN));
            bars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int pr, boolean fromUser) {
                    if (quiet[0] || !fromUser) return;
                    e[idx] = pr + Pure.EQ_MIN;
                    vals[idx].setText(Pure.dbLabel(e[idx]));
                    a.prefs.edit().putString(Prefs.SOUND_FX_EQ, Pure.formatEq(e)).apply();
                    push();
                }

                @Override
                public void onStartTrackingTouch(SeekBar sb) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar sb) {
                }
            });
        }

        // 칩·강도·막대를 지금 값으로 맞추기 (코드로 바꿀 때는 리스너가 저장하지 않게)
        final Runnable sync = () -> {
            quiet[0] = true;
            try {
                int p = cur[0];
                for (int i = 0; i < chip.length; i++) paintChip(chip[i], i == p);
                desc.setText(Pure.DESCS[p]);
                int k = strength(p);
                kBar.setProgress(k);
                kBar.setEnabled(p > 0);
                kVal.setText(p > 0 ? k + "%" : "—");
                for (int i = 0; i < bars.length; i++) {
                    bars[i].setProgress(e[i] - Pure.EQ_MIN);
                    vals[i].setText(Pure.dbLabel(e[i]));
                }
            } finally {
                quiet[0] = false;
            }
        };
        for (int i = 0; i < chip.length; i++) {
            final int idx = i;
            chip[i] = makeChip(Pure.NAMES[i]);
            chip[i].setOnClickListener(v -> {
                cur[0] = idx;
                a.prefs.edit().putInt(Prefs.SOUND_FX, idx).apply();
                sync.run();
                push();
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, a.dp(34));
            cl.rightMargin = a.dp(6);
            chips.addView(chip[i], cl);
        }
        kBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int pr, boolean fromUser) {
                if (quiet[0] || !fromUser || cur[0] == 0) return;
                a.prefs.edit().putInt(Prefs.SOUND_FX_K + cur[0], Pure.clampK(pr)).apply();
                kVal.setText(pr + "%");
                push();
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        sync.run();

        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(true);
        sv.setScrollbarFadingEnabled(false);
        sv.addView(box);
        card.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(LIST_DP)));

        // 아래: EQ 처음대로 · 끄기 · 닫기
        LinearLayout foot = new LinearLayout(a);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        TextView reset = footButton("EQ 처음대로");
        reset.setOnClickListener(b -> {
            for (int i = 0; i < e.length; i++) e[i] = 0;
            a.prefs.edit().putString(Prefs.SOUND_FX_EQ, Pure.formatEq(e)).apply();
            sync.run();
            push();
            a.toast("이퀄라이저를 모두 0으로 돌렸어요");
        });
        foot.addView(reset, new LinearLayout.LayoutParams(0, a.dp(40), 1f));
        TextView off = footButton("끄기");
        off.setOnClickListener(b -> {
            cur[0] = 0;
            for (int i = 0; i < e.length; i++) e[i] = 0;
            a.prefs.edit().putInt(Prefs.SOUND_FX, 0).putString(Prefs.SOUND_FX_EQ, Pure.formatEq(e)).apply();
            sync.run();
            push();
            a.toast("음장 효과를 껐어요 (원음)");
        });
        foot.addView(off, new LinearLayout.LayoutParams(0, a.dp(40), 1f));
        TextView close = footButton("닫기");
        foot.addView(close, new LinearLayout.LayoutParams(0, a.dp(40), 1f));
        card.addView(foot);

        dlg = new Dialog(a);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(card);
        close.setOnClickListener(b -> dlg.dismiss());
        dlg.setOnDismissListener(d -> {
            dlg = null;
            refreshPill();
            if (fromControls) a.video.releaseListAfterList();   // 제어창 3초를 다시 센다
        });
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            // 뒤를 어둡게 하지 않는다 — 영상을 보며 고르게
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0f);
        }
        dlg.show();
        fitWidth();
    }

    private LinearLayout barRow(String label, SeekBar bar, TextView val, ColorStateList tint, int max) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(a);
        name.setText(label);
        name.setTextColor(a.color(R.color.on_surface));
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        name.setMinWidth(a.dp(58));
        row.addView(name);
        bar.setMax(max);
        bar.setProgressTintList(tint);
        bar.setThumbTintList(tint);
        row.addView(bar, new LinearLayout.LayoutParams(0, a.dp(36), 1f));
        row.addView(val);
        return row;
    }

    private TextView valueText() {
        TextView t = new TextView(a);
        t.setTextColor(a.color(R.color.on_surface_variant));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setMinWidth(a.dp(48));
        t.setGravity(Gravity.END);
        return t;
    }

    private TextView makeChip(String text) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(a.dp(12), 0, a.dp(12), 0);
        t.setClickable(true);
        return t;
    }

    /** 고른 칩 = 옅은 강조 바탕 + 강조 테두리·글자 (다른 켜짐 표시와 같은 모양) */
    private void paintChip(TextView t, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(a.dp(17));
        g.setColor(on ? a.accentSoft() : 0x00000000);
        g.setStroke(Math.max(1, a.dp(1)), on ? a.accent() : a.color(R.color.outline));
        t.setBackground(g);
        t.setTextColor(on ? a.accent() : a.color(R.color.on_surface));
        t.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    private TextView footButton(String label) {
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(a.accent());
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        TypedValue tv = new TypedValue();
        if (a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
            t.setBackgroundResource(tv.resourceId);   // 누를 때 물결
        }
        return t;
    }

    /** 폭 = 화면폭, 최대 560dp (색감 창과 같음) */
    private void fitWidth() {
        if (dlg == null) return;
        Window w = dlg.getWindow();
        if (w == null) return;
        DisplayMetrics dm = a.getResources().getDisplayMetrics();
        int width = Math.min(dm.widthPixels, a.dp(560));
        w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
