package com.hsh.mybrowser;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * **화질 색감 조절** (2.0.63, 사용자 요청 — 예전 "화질 개선"을 바꿈, 시안 승인).
 *
 * <p>역할 나누기(사용자: "필터와 겹치지 않게"): 분위기 세트는 {@link VideoFilter}(필터), 이 창은 **숫자로 직접 만지는 보정**만.
 * <ul>
 *   <li>빛: 밝기·대비·감마(중간 밝기)</li>
 *   <li>색: 채도·색온도(따뜻함↔차가움)·틴트(초록↔분홍)</li>
 *   <li>빨강·초록·파랑: 그 색의 양 (화면 전체에서 — 특정 물체 색만 고르는 건 매 프레임 다시 그려야 해서 안 함)</li>
 *   <li>디테일: 노이즈(움직이는 알갱이)·선명도</li>
 * </ul>
 * 예전의 가로줄·격자줄(질감 = 필터 몫)과 720p 제한(색감 조절엔 필요 없음 — 사용자)은 뺐다.
 * 실제 효과는 assets/js/video_fx.js (`__mybFx({on, br, ct, gm, sa, tp, tn, r, g, b, nz, sp})`, 원본 보기 `__mybFxCompare`).
 * 설정은 `Prefs.VIDEO_FX` 한 줄(이름 그대로) — 예전 값(grain·sharp·color)은 노이즈·선명도·채도로 옮겨 읽는다(`Pure.parse`).
 */
final class VideoFx implements Feature {
    final MainActivity a;

    VideoFx(MainActivity a) {
        this.a = a;
    }

    private Dialog dlg;

    // ------------------------------------------------------------------ 안드로이드 없이 도는 부분

    /**
     * 설정값 읽기·쓰기 (tests/VideoFxCheck.java가 일반 자바로 돌림).
     * 값 배열: [0] = 켜짐(0/1), [1..] = KEYS 순서의 막대 값(MIN~MAX, 0 = 그대로).
     * ※ 안드로이드 클래스를 넣지 말 것 (CLAUDE.md 함정: ClassFormatError)
     */
    static final class Pure {
        private Pure() {
        }

        static final String[] KEYS = {"on", "br", "ct", "gm", "sa", "tp", "tn", "r", "g", "b", "nz", "sp"};
        static final String[] NAMES = {"", "밝기", "대비", "감마", "채도", "색온도", "틴트", "빨강", "초록", "파랑", "노이즈", "선명도"};
        static final int[] MIN = {0, -50, -50, -50, -100, -50, -50, -50, -50, -50, 0, 0};
        static final int[] MAX = {1, 50, 50, 50, 100, 50, 50, 50, 50, 50, 100, 100};
        /** 구역 (창에서 제목 아래 묶음): 시작 칸 번호 */
        static final String[] SECTIONS = {"빛", "색", "빨강·초록·파랑", "디테일"};
        static final int[] SECTION_START = {1, 4, 7, 10};

        static int[] defaults() {
            return new int[KEYS.length];   // 모두 0 = 꺼짐·그대로
        }

        /**
         * "on=1;br=10;..." → 값 배열. 없거나 망가진 칸·범위 밖 칸은 그 칸만 처음 값(0).
         * 예전 화질 개선 값(2.0.62까지: grain·sharp·color)만 있으면 노이즈·선명도·채도로 옮긴다.
         */
        static int[] parse(String s) {
            int[] v = defaults();
            if (s == null) return v;
            boolean anyNew = false;
            int oldGrain = 0, oldSharp = 0, oldColor = 0;
            for (String part : s.split(";")) {
                int eq = part.indexOf('=');
                if (eq < 0) continue;
                String k = part.substring(0, eq).trim();
                int n;
                try {
                    n = Integer.parseInt(part.substring(eq + 1).trim());
                } catch (NumberFormatException e) {
                    continue;
                }
                if (k.equals("grain")) oldGrain = n;
                else if (k.equals("sharp")) oldSharp = n;
                else if (k.equals("color")) oldColor = n;
                for (int i = 0; i < KEYS.length; i++) {
                    if (!KEYS[i].equals(k)) continue;
                    if (i > 0) anyNew = true;
                    if (n >= MIN[i] && n <= MAX[i]) v[i] = n;
                }
            }
            if (!anyNew) {
                // 2.0.63 옮기기: 그레인 → 노이즈, 선명하게 → 선명도, 색감·대비 → 채도
                v[idx("nz")] = clamp(idx("nz"), oldGrain);
                v[idx("sp")] = clamp(idx("sp"), oldSharp);
                v[idx("sa")] = clamp(idx("sa"), oldColor);
            }
            return v;
        }

        static int idx(String key) {
            for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(key)) return i;
            return -1;
        }

        static int clamp(int i, int n) {
            return Math.max(MIN[i], Math.min(MAX[i], n));
        }

        static String format(int[] v) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < KEYS.length; i++) {
                if (i > 0) b.append(';');
                b.append(KEYS[i]).append('=').append(v[i]);
            }
            return b.toString();
        }

        /** __mybFx에 넘길 자바스크립트 객체 글 "{on:1,br:10,...}" */
        static String toJs(int[] v) {
            StringBuilder b = new StringBuilder("{");
            for (int i = 0; i < KEYS.length; i++) {
                if (i > 0) b.append(',');
                b.append(KEYS[i]).append(':').append(v[i]);
            }
            return b.append('}').toString();
        }

        /** 켜져 있고 하나라도 0이 아닌 막대가 있는지 */
        static boolean active(int[] v) {
            if (v[0] == 0) return false;
            for (int i = 1; i < v.length; i++) if (v[i] != 0) return true;
            return false;
        }

        // ---------------------------------------------------------- 내 색감 저장 칸 (2.0.68)

        /** 저장 칸 수 (사용자 그림: + 옆 동그라미 3개) */
        static final int SLOTS = 3;
        /** 칸 이름 최대 글자 (칸 안에 보이게) */
        static final int NAME_MAX = 6;

        /** 저장 글 "이름~on=1;br=…|이름~…|" → 칸마다 이름 (빈 칸 = null) */
        static String[] presetNames(String s) {
            String[] out = new String[SLOTS];
            String[] parts = s == null ? new String[0] : s.split("\\|", -1);
            for (int i = 0; i < SLOTS && i < parts.length; i++) {
                int t = parts[i].indexOf('~');
                if (t <= 0) continue;
                out[i] = cleanName(parts[i].substring(0, t));
            }
            return out;
        }

        /** 저장 글 → 칸마다 값 배열 (빈 칸 = null) */
        static int[][] presetVals(String s) {
            int[][] out = new int[SLOTS][];
            String[] parts = s == null ? new String[0] : s.split("\\|", -1);
            for (int i = 0; i < SLOTS && i < parts.length; i++) {
                int t = parts[i].indexOf('~');
                if (t <= 0 || cleanName(parts[i].substring(0, t)) == null) continue;
                out[i] = parse(parts[i].substring(t + 1));
                out[i][0] = 1;
            }
            return out;
        }

        static String formatPresets(String[] names, int[][] vals) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < SLOTS; i++) {
                if (i > 0) b.append('|');
                String n = names[i] == null ? null : cleanName(names[i]);
                if (n != null && vals[i] != null) b.append(n).append('~').append(format(vals[i]));
            }
            return b.toString();
        }

        /** 이름 다듬기 — 구분 글자(|·~) 빼고 앞뒤 공백 없이 최대 NAME_MAX자, 비면 null */
        static String cleanName(String n) {
            if (n == null) return null;
            String c = n.replace("|", "").replace("~", "").trim();
            if (c.length() > NAME_MAX) c = c.substring(0, NAME_MAX);
            return c.isEmpty() ? null : c;
        }

        /** 막대 값이 같은가 (켜짐 칸은 빼고 비교) — 지금 쓰는 칸을 강조할 때 */
        static boolean same(int[] x, int[] y) {
            if (x == null || y == null || x.length != y.length) return false;
            for (int i = 1; i < x.length; i++) if (x[i] != y[i]) return false;
            return true;
        }

        /** 칸 모양 (2.0.71): 빈 칸 · 보통 · 고른 칸 · 고른 칸인데 값이 바뀜(이름 •, 저장하기) */
        static final int SLOT_EMPTY = 0, SLOT_PLAIN = 1, SLOT_PICKED = 2, SLOT_EDITED = 3;

        /** i번 칸 모양 — 강조는 고른 칸(lastSlot) 하나만, 값이 같은 다른 칸은 보통 */
        static int slotState(int i, int lastSlot, int[][] vals, int[] v) {
            if (vals == null || i < 0 || i >= vals.length || vals[i] == null) return SLOT_EMPTY;
            if (i != lastSlot) return SLOT_PLAIN;
            return same(vals[i], v) ? SLOT_PICKED : SLOT_EDITED;
        }

        /** 같은 이름의 칸 번호 (-1 = 없음) — `+`로 같은 이름을 적으면 새 칸 대신 그 칸을 바꾼다 (2.0.70) */
        static int indexOfName(String[] names, String name) {
            if (names == null || name == null) return -1;
            for (int i = 0; i < SLOTS && i < names.length; i++) if (name.equals(names[i])) return i;
            return -1;
        }

        /** 지금 막대 값과 같은 칸 (-1 = 없음) — 창을 열 때 '불러온 칸'으로 삼는다 (2.0.70) */
        static int matchSlot(int[][] vals, int[] v) {
            if (vals == null) return -1;
            for (int i = 0; i < SLOTS && i < vals.length; i++) if (vals[i] != null && same(vals[i], v)) return i;
            return -1;
        }

        /**
         * 아래 줄 '저장하기'를 보일까 (2.0.70) — 불러온 칸이 있고, 그 칸이 아직 있고, 막대가 그 칸과 다를 때만.
         * 범위 밖 번호·지운 칸·망가진 값은 모두 숨김 (버튼은 늘 붙어 있고 보이기만 바꾼다).
         */
        static boolean saveVisible(int lastSlot, int[][] vals, int[] v) {
            if (vals == null || v == null || lastSlot < 0 || lastSlot >= SLOTS || lastSlot >= vals.length) return false;
            return vals[lastSlot] != null && !same(vals[lastSlot], v);
        }

        static int firstEmpty(int[][] vals) {
            for (int i = 0; i < SLOTS; i++) if (vals[i] == null) return i;
            return -1;
        }

        /** 막대가 하나라도 0이 아닌가 (모두 0이면 저장할 게 없다) */
        static boolean anyMoved(int[] v) {
            for (int i = 1; i < v.length; i++) if (v[i] != 0) return true;
            return false;
        }

        /** 막대 옆 글: 양쪽으로 움직이는 칸은 +/− 붙임 */
        static String label(int i, int val) {
            if (MIN[i] < 0 && val > 0) return "+" + val;
            return String.valueOf(val);
        }
    }

    // ------------------------------------------------------------------ 설정·적용

    int[] values() {
        return Pure.parse(a.prefs.getString(Prefs.VIDEO_FX, null));
    }

    boolean isOn() {
        return Pure.active(values());
    }

    /** 메뉴 글: "🎨 화질 색감 조절: 켬" */
    String menuTitle() {
        return "🎨 화질 색감 조절: " + (isOn() ? "켬" : "꺼짐");
    }

    /** 새 페이지에 넣기 (홈 화면 제외) */
    @Override
    public String pageScript(String url) {
        return MainActivity.isHome(url) ? "" : script();
    }

    /** 새 페이지에 넣을 스크립트 (꺼져 있으면 빈 글) */
    String script() {
        int[] v = values();
        return Pure.active(v) ? Js.VIDEO_FX + "__mybFx(" + Pure.toJs(v) + ");" : "";
    }

    private void save(int[] v) {
        a.prefs.edit().putString(Prefs.VIDEO_FX, Pure.format(v)).apply();
        apply(v);
        refreshPill();
    }

    /** 지금 페이지에 바로 적용 (꺼질 땐 스크립트가 있을 때만 끔) */
    void apply(int[] v) {
        if (a.web == null || MainActivity.isHome(a.currentUrl)) return;
        if (Pure.active(v)) a.web.evaluateJavascript(Js.VIDEO_FX + "__mybFx(" + Pure.toJs(v) + ");", null);
        else a.web.evaluateJavascript("window.__mybFx&&__mybFx({on:0});", null);
    }

    private void compare(boolean on) {
        if (a.web != null) a.web.evaluateJavascript("window.__mybFxCompare&&__mybFxCompare(" + on + ");", null);
    }

    // ------------------------------------------------------------------ 설정 창

    // ------------------------------------------------------------------ 전체화면 제어창 알약 (2.0.65)

    private TextView pill;

    /** 제어창 2줄 `색감` 알약 — `필터` 옆, 켜져 있으면 파란 글자 (사용자 요청) */
    TextView buildPill() {
        pill = a.video.pill("색감");
        pill.setOnClickListener(x -> {
            a.video.holdListForList();   // 조절하는 동안 제어창 3초 숨김 멈춤 (필터·비율 목록과 같은 길)
            showDialog(true);
        });
        refreshPill();
        return pill;
    }

    void refreshPill() {
        if (pill == null) return;
        pill.setTextColor(isOn() ? 0xFF8AB4F8 : android.graphics.Color.WHITE);
        pill.setContentDescription("화질 색감 조절: " + (isOn() ? "켬" : "꺼짐"));
    }

    void showDialog() {
        showDialog(false);
    }

    /** 창 안 막대 영역 높이 — 막대 3줄쯤 (2.0.64, 사용자: "3개 정도만 보이게, 나머지는 밀어서") */
    private static final int LIST_DP = 150;

    /**
     * 색감 조절 창 (2.0.64 — 사용자 요청): **화면 아래 낮은 띠**, 뒤를 어둡게 하지 않는다 → 막대를 움직이며 영상 색을 그대로 본다.
     * 머리 = 제목 · 켜기 스위치, 가운데 = 막대 3줄쯤 보이는 스크롤(빛·색·빨강초록파랑·디테일 순, 위아래로 밀기),
     * 아래 = [원본 보기(누르는 동안)] [처음대로] [닫기]. 막대를 움직이면 스위치가 저절로 켜진다. 움직이는 대로 바로 적용·저장.
     */
    @SuppressLint("ClickableViewAccessibility")
    void showDialog(boolean fromControls) {
        if (MainActivity.isHome(a.currentUrl)) {
            a.toast("영상이 있는 사이트에서 써 보세요 (설정은 지금 바꿔도 돼요)");
        }
        final int[] v = values();
        liveV = v;
        lastSlot = Pure.matchSlot(slotVals(), v);   // 2.0.70: 지금 값이 저장 칸과 같으면 그 칸을 불러온 것으로
        ColorStateList tint = ColorStateList.valueOf(a.accent());

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.color(R.color.surface));
        float r = a.dp(20);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        bg.setStroke(Math.max(1, a.dp(1)), a.color(R.color.outline));
        card.setBackground(bg);
        card.setPadding(a.dp(16), a.dp(8), a.dp(16), a.dp(6));

        // 머리: 제목 + 켜기 스위치 (한 줄)
        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(a);
        title.setText("🎨 화질 색감 조절");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(a.color(R.color.on_surface));
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final Switch sw = new Switch(a);
        sw.setThumbTintList(tint);
        sw.setChecked(v[0] == 1);
        sw.setContentDescription("색감 조절 켜기");
        head.addView(sw);
        card.addView(head);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, a.dp(4));

        final int n = Pure.KEYS.length;
        final SeekBar[] bars = new SeekBar[n];
        final TextView[] vals = new TextView[n];
        final boolean[] quiet = {false}; // 코드로 바꿀 때 서로 부르지 않게
        int sec = 0;
        for (int i = 1; i < n; i++) {
            if (sec < Pure.SECTION_START.length && Pure.SECTION_START[sec] == i) {
                TextView st = new TextView(a);
                st.setText(Pure.SECTIONS[sec]);
                st.setTextColor(a.accent());
                st.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                st.setTypeface(Typeface.DEFAULT_BOLD);
                st.setPadding(0, a.dp(sec == 0 ? 2 : 8), 0, 0);
                box.addView(st);
                sec++;
            }
            final int idx = i;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = new TextView(a);
            name.setText(Pure.NAMES[i]);
            name.setTextColor(a.color(R.color.on_surface));
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            name.setMinWidth(a.dp(54));
            row.addView(name);
            bars[i] = new SeekBar(a);
            bars[i].setMax(Pure.MAX[i] - Pure.MIN[i]);
            bars[i].setProgressTintList(tint);
            bars[i].setThumbTintList(tint);
            row.addView(bars[i], new LinearLayout.LayoutParams(0, a.dp(36), 1f));
            vals[i] = new TextView(a);
            vals[i].setTextColor(a.color(R.color.on_surface_variant));
            vals[i].setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            vals[i].setMinWidth(a.dp(36));
            vals[i].setGravity(Gravity.END);
            row.addView(vals[i]);
            box.addView(row);
            bars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                    if (quiet[0] || !fromUser) return;
                    v[idx] = p + Pure.MIN[idx];
                    vals[idx].setText(Pure.label(idx, v[idx]));
                    if (v[idx] != 0 && !sw.isChecked()) {
                        quiet[0] = true;
                        try {
                            sw.setChecked(true);
                        } finally {
                            quiet[0] = false;
                        }
                        v[0] = 1;
                    }
                    save(v);
                    if (refreshSlots != null) refreshSlots.run();
                }

                @Override
                public void onStartTrackingTouch(SeekBar sb) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar sb) {
                }
            });
        }
        final Runnable syncAll = () -> {
            quiet[0] = true;
            try {
                for (int i = 1; i < n; i++) {
                    bars[i].setProgress(v[i] - Pure.MIN[i]);
                    vals[i].setText(Pure.label(i, v[i]));
                }
            } finally {
                quiet[0] = false;
            }
        };
        syncAll.run();
        sw.setOnCheckedChangeListener((b, on) -> {
            v[0] = on ? 1 : 0;
            if (quiet[0]) return;
            save(v);
            a.toast(on ? "색감 조절을 켰어요" : "색감 조절을 껐어요");
            if (refreshSlots != null) refreshSlots.run();
        });

        // 2.0.68: 내 색감 저장 칸 — [+] [밤] [선명] [빈 칸] (사용자 그림 45978: 제목 옆 + 와 동그라미 3개)
        //   + = 지금 막대를 빈 칸에 이름 붙여 저장 · 칸 누름 = 그 색감 적용 · 칸 길게 = 이름 바꾸기·덮어쓰기·지우기
        final Runnable applyNow = () -> {
            quiet[0] = true;
            try {
                sw.setChecked(true);
            } finally {
                quiet[0] = false;
            }
            syncAll.run();
            save(v);
        };
        View strip = buildSlots(v, applyNow);
        boolean wide = a.getResources().getDisplayMetrics().widthPixels >= a.dp(460);
        if (wide) {
            // 넓으면 그림처럼 제목 옆 한 줄
            title.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            sl.leftMargin = a.dp(12);
            head.addView(strip, 1, sl);
        } else {
            // 폴드 전면처럼 좁으면 제목 아래 한 줄
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.topMargin = a.dp(2);
            sl.bottomMargin = a.dp(4);
            card.addView(strip, 1, sl);
        }

        // 막대 3줄쯤만 보이는 스크롤 — 나머지는 위아래로 밀어서
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(true);
        sv.setScrollbarFadingEnabled(false);
        sv.addView(box);
        card.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(LIST_DP)));

        // 아래: 원본 보기(누르는 동안) · 처음대로 · 닫기
        LinearLayout foot = new LinearLayout(a);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        TextView orig = footButton("원본 보기");
        orig.setContentDescription("누르고 있으면 원본 보기");
        orig.setOnTouchListener((b, e) -> {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                compare(true);
                b.setPressed(true);
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                compare(false);
                b.setPressed(false);
            }
            return true;
        });
        foot.addView(orig, new LinearLayout.LayoutParams(0, a.dp(40), 1f));
        TextView reset = footButton("처음대로");
        reset.setOnClickListener(b -> {
            for (int i = 1; i < n; i++) v[i] = 0;
            syncAll.run();
            save(v);
            if (refreshSlots != null) refreshSlots.run();
            a.toast("모든 막대를 그대로(0)로 돌렸어요");
        });
        foot.addView(reset, new LinearLayout.LayoutParams(0, a.dp(40), 1f));
        // 2.0.70: 불러온 칸을 고치면 '저장하기' (사용자: 원본 보기·처음대로·저장하기·닫기). 늘 붙어 있고 보이기만 바꾼다.
        saveBtn = footButton("저장하기");
        saveBtn.setVisibility(View.GONE);
        saveBtn.setOnClickListener(b -> {
            int[][] slotV = slotVals();
            if (!Pure.saveVisible(lastSlot, slotV, v)) {   // 그사이 지웠거나 같아졌으면 아무것도 안 함
                updateSaveBtn();
                return;
            }
            String[] sn = slotNames();
            slotV[lastSlot] = v.clone();
            slotV[lastSlot][0] = 1;
            storeSlots(sn, slotV);
            if (refreshSlots != null) refreshSlots.run();
            a.toast("'" + sn[lastSlot] + "'에 저장했어요");
        });
        foot.addView(saveBtn, new LinearLayout.LayoutParams(0, a.dp(40), 1f));
        TextView close = footButton("닫기");
        foot.addView(close, new LinearLayout.LayoutParams(0, a.dp(40), 1f));
        card.addView(foot);

        dlg = new Dialog(a);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(card);
        close.setOnClickListener(b -> dlg.dismiss());
        dlg.setOnDismissListener(d -> {
            compare(false);
            dlg = null;
            refreshSlots = null;   // 2.0.70: 닫힌 창의 칸·버튼을 건드리지 않게
            saveBtn = null;
            liveV = null;
            refreshSlots = null;
            if (fromControls) a.video.releaseListAfterList();   // 제어창 3초를 다시 센다
        });
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            // 2.0.64: 뒤를 어둡게 하지 않는다 — 영상 색이 바뀌는 걸 그대로 보며 고르게
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0f);
        }
        dlg.show();
        fitWidth();
        updateSaveBtn();
    }

    // ------------------------------------------------------------------ 내 색감 저장 칸 (2.0.68)

    /** 저장 칸을 다시 칠하기 (켜기 스위치·막대가 바뀌면) — 창이 열려 있는 동안만 */
    private Runnable refreshSlots;
    /** 마지막으로 불러오거나 저장한 칸 (-1 = 없음) — 그 뒤 막대를 바꾸면 아래 줄에 '저장하기' (2.0.70) */
    private int lastSlot = -1;
    /** 아래 줄 '저장하기' — 창을 만들 때 한 번 붙이고 **보이기·숨기기만** 바꾼다 (붙였다 뗐다 하지 않음 — 2.0.46·2.0.58 사고 교훈) */
    private TextView saveBtn;
    /** 창이 쥔 막대 값 (저장하기가 쓴다) */
    private int[] liveV;

    /** '저장하기' 보이기/숨기기 — 바뀔 때만 setVisibility (같은 값을 다시 넣지 않음) */
    private void updateSaveBtn() {
        if (saveBtn == null || liveV == null) return;
        int want = Pure.saveVisible(lastSlot, slotVals(), liveV) ? View.VISIBLE : View.GONE;
        if (saveBtn.getVisibility() != want) saveBtn.setVisibility(want);
    }

    private String[] slotNames() {
        return Pure.presetNames(a.prefs.getString(Prefs.VIDEO_FX_PRESETS, null));
    }

    private int[][] slotVals() {
        return Pure.presetVals(a.prefs.getString(Prefs.VIDEO_FX_PRESETS, null));
    }

    private void storeSlots(String[] names, int[][] vals) {
        a.prefs.edit().putString(Prefs.VIDEO_FX_PRESETS, Pure.formatPresets(names, vals)).apply();
    }

    /** [+] + 칸 3개 — 칸 누름 = 적용, 길게 = 고치기 */
    private View buildSlots(final int[] v, final Runnable applyNow) {
        LinearLayout strip = new LinearLayout(a);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        TextView plus = slotChip("+");
        plus.setContentDescription("지금 색감 저장");
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(a.dp(34), a.dp(32));
        pl.rightMargin = a.dp(6);
        strip.addView(plus, pl);
        final TextView[] chips = new TextView[Pure.SLOTS];
        for (int i = 0; i < Pure.SLOTS; i++) {
            chips[i] = slotChip("");
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, a.dp(32), 1f);
            cl.leftMargin = a.dp(3);
            cl.rightMargin = a.dp(3);
            strip.addView(chips[i], cl);
        }
        refreshSlots = () -> {
            String[] names = slotNames();
            int[][] vals = slotVals();
            for (int i = 0; i < Pure.SLOTS; i++) {
                boolean has = vals[i] != null;
                // 2.0.71: 강조는 '값이 같은 칸'이 아니라 **누른(불러온) 칸** — 값이 같은 다른 칸이 켜지거나,
                // 막대를 조금 움직이면 아무 칸도 안 켜져서 어느 칸을 골랐는지 몰랐다 (사용자 영상 46057)
                int st = Pure.slotState(i, lastSlot, vals, v);
                boolean cur = st != Pure.SLOT_PLAIN && st != Pure.SLOT_EMPTY;
                boolean edited = st == Pure.SLOT_EDITED;
                chips[i].setText(st == Pure.SLOT_EMPTY ? "빈 칸" : edited ? names[i] + " •" : names[i]);
                chips[i].setTextColor(cur ? a.onAccent() : has ? a.color(R.color.on_surface) : a.color(R.color.on_surface_variant));
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(a.dp(16));
                g.setColor(cur ? a.accent() : has ? a.color(R.color.surface_variant) : 0x00000000);
                g.setStroke(Math.max(1, a.dp(1)), cur ? a.accent() : a.color(R.color.outline));
                chips[i].setBackground(g);
                chips[i].setContentDescription(has ? "저장한 색감 " + names[i]
                        + (edited ? " (고른 칸 · 바뀜, 저장하기로 덮어쓰기)" : cur ? " (고른 칸)" : "") : "빈 칸 — 눌러서 지금 색감 저장");
            }
            updateSaveBtn();   // 2.0.70
            GradientDrawable pg = new GradientDrawable();
            pg.setShape(GradientDrawable.OVAL);
            pg.setColor(a.color(R.color.surface_variant));
            plus.setBackground(pg);
            plus.setTextColor(a.accent());
        };
        plus.setOnClickListener(x -> {
            if (!Pure.anyMoved(v)) {
                a.toast("막대를 움직여 색감을 만든 뒤 저장해 주세요");
                return;
            }
            int at = Pure.firstEmpty(slotVals());
            if (at >= 0) askName(at, "", v);
            else askOverwrite(v);
        });
        for (int i = 0; i < Pure.SLOTS; i++) {
            final int k = i;
            chips[i].setOnClickListener(x -> {
                int[][] vals = slotVals();
                if (vals[k] == null) {
                    if (!Pure.anyMoved(v)) {
                        a.toast("막대를 움직여 색감을 만든 뒤 저장해 주세요");
                        return;
                    }
                    askName(k, "", v);
                    return;
                }
                System.arraycopy(vals[k], 0, v, 0, v.length);
                lastSlot = k;   // 2.0.70: 이 칸을 고치면 '저장하기'
                v[0] = 1;
                applyNow.run();
                refreshSlots.run();
                a.toast("'" + slotNames()[k] + "' 색감을 적용했어요");
            });
            chips[i].setOnLongClickListener(x -> {
                if (slotVals()[k] == null) return false;
                slotMenu(k, v);
                return true;
            });
        }
        refreshSlots.run();
        return strip;
    }

    private TextView slotChip(String text) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(a.dp(6), 0, a.dp(6), 0);
        t.setClickable(true);
        return t;
    }

    /** 이름 묻기 → k칸에 지금 막대 저장 */
    private void askName(int k, String current, int[] v) {
        LinearLayout box = SheetUi.card(a, 24);
        box.addView(SheetUi.heading(a, "색감 이름", 17));
        box.addView(SheetUi.caption(a, "칸에 보일 이름이에요 (최대 " + Pure.NAME_MAX + "자, 예: 밤·선명)"));
        final EditText in = SheetUi.input(a, current, "예: 밤", Pure.NAME_MAX);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = a.dp(12);
        p.bottomMargin = a.dp(12);
        box.addView(in, p);
        final Dialog[] h = new Dialog[1];
        box.addView(SheetUi.buttons(a, "취소", x -> h[0].dismiss(), "저장", a.accent(), a.onAccent(), x -> {
            String name = Pure.cleanName(in.getText().toString());
            if (name == null) {
                a.toast("이름을 적어 주세요");
                return;
            }
            String[] names = slotNames();
            int[][] vals = slotVals();
            // 2.0.70: 이미 있는 이름이면 새 칸을 만들지 않고 그 칸을 새 값으로 (같은 이름 두 칸이 생기던 것)
            int same = Pure.indexOfName(names, name);
            int dst = same >= 0 ? same : k;
            names[dst] = name;
            vals[dst] = v.clone();
            vals[dst][0] = 1;
            storeSlots(names, vals);
            lastSlot = dst;
            h[0].dismiss();
            if (refreshSlots != null) refreshSlots.run();
            a.toast(same >= 0 ? "'" + name + "' 칸을 새 값으로 바꿨어요" : "'" + name + "' 칸에 저장했어요");
        }));
        h[0] = SheetUi.cardDialog(a, box);
        h[0].show();
    }

    /** 칸이 다 찼을 때 — 어느 칸에 덮어쓸지 */
    private void askOverwrite(int[] v) {
        LinearLayout box = SheetUi.card(a, 24);
        box.addView(SheetUi.heading(a, "어느 칸에 덮어쓸까요?", 17));
        final Dialog[] h = new Dialog[1];
        String[] names = slotNames();
        for (int i = 0; i < Pure.SLOTS; i++) {
            final int k = i;
            box.addView(SheetUi.cardChoice(a, names[i], false, x -> {
                h[0].dismiss();
                askName(k, names[k], v);
            }));
        }
        h[0] = SheetUi.cardDialog(a, box);
        h[0].show();
    }

    /** 칸 길게 — 이름 바꾸기 · 지금 값으로 덮어쓰기 · 지우기 */
    private void slotMenu(int k, int[] v) {
        String[] names = slotNames();
        LinearLayout box = SheetUi.card(a, 24);
        box.addView(SheetUi.heading(a, "'" + names[k] + "' 칸", 17));
        final Dialog[] h = new Dialog[1];
        box.addView(SheetUi.cardRow(a, "이름 바꾸기", null, x -> {
            h[0].dismiss();
            String[] n2 = slotNames();
            int[][] v2 = slotVals();
            LinearLayout b2 = SheetUi.card(a, 24);
            b2.addView(SheetUi.heading(a, "새 이름", 17));
            final EditText in = SheetUi.input(a, n2[k], "예: 밤", Pure.NAME_MAX);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = a.dp(12);
            p.bottomMargin = a.dp(12);
            b2.addView(in, p);
            final Dialog[] h2 = new Dialog[1];
            b2.addView(SheetUi.buttons(a, "취소", y -> h2[0].dismiss(), "바꾸기", a.accent(), a.onAccent(), y -> {
                String nm = Pure.cleanName(in.getText().toString());
                if (nm == null) {
                    a.toast("이름을 적어 주세요");
                    return;
                }
                n2[k] = nm;
                storeSlots(n2, v2);
                h2[0].dismiss();
                if (refreshSlots != null) refreshSlots.run();
            }));
            h2[0] = SheetUi.cardDialog(a, b2);
            h2[0].show();
        }));
        box.addView(SheetUi.cardRow(a, "지금 막대 값으로 덮어쓰기", null, x -> {
            h[0].dismiss();
            if (!Pure.anyMoved(v)) {
                a.toast("막대가 모두 0이에요");
                return;
            }
            String[] n2 = slotNames();
            int[][] v2 = slotVals();
            v2[k] = v.clone();
            v2[k][0] = 1;
            storeSlots(n2, v2);
            lastSlot = k;
            if (refreshSlots != null) refreshSlots.run();
            a.toast("'" + n2[k] + "' 칸을 지금 색감으로 바꿨어요");
        }));
        box.addView(SheetUi.cardRow(a, "지우기", null, x -> {
            h[0].dismiss();
            String[] n2 = slotNames();
            int[][] v2 = slotVals();
            String old = n2[k];
            n2[k] = null;
            v2[k] = null;
            storeSlots(n2, v2);
            if (lastSlot == k) lastSlot = -1;   // 2.0.70: 지운 칸에는 저장할 수 없다
            if (refreshSlots != null) refreshSlots.run();
            a.toast("'" + old + "' 칸을 지웠어요");
        }));
        h[0] = SheetUi.cardDialog(a, box);
        h[0].show();
    }

    /** 아래 줄 글자 단추 (강조색 글자, 가운데) */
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

    /** 창 폭: 폴드를 펴면 너무 넓지 않게 (최대 560dp) */
    private void fitWidth() {
        if (dlg == null) return;
        Window w = dlg.getWindow();
        if (w == null) return;
        DisplayMetrics dm = a.getResources().getDisplayMetrics();
        int width = Math.min(dm.widthPixels, a.dp(560));
        w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** 폴드 펴기·접기, 회전 (MainActivity.onConfigurationChanged) */
    @Override
    public void onScreenChanged() {
        fitWidth();
    }
}
