package com.hsh.mybrowser;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Random;

/**
 * 화질 필터 (2.0.61, 사용자 요청 — 시안 승인): 사진 앱 필터처럼 영상 분위기를 통째로 바꾼다.
 *
 * <p>10가지(80년대 비디오·옛날 필름·빛바랜 폴라로이드·따뜻한 노을·영화 같은 청록·흑백·80년대 미국 영화·80년대 드라마·깨끗한 흑백·영화관 필름) + 원본.
 * 2.0.62: 강도 막대(0~150%, 필터마다 따로 기억 `Prefs.VIDEO_FILTER_K` + 번호) · 그림 10장(2칸 5줄, 길면 창 안에서 위아래로).
 * 고르는 창은 같은 장면에 필터를 씌운 **작은 그림 6장**(앱이 직접 그림 — `thumb`), 누르면 바로 영상에 입혀지고 창은 열린 채.
 * <b>끌 때까지 모든 영상에 유지</b>(`Prefs.VIDEO_FILTER`, 페이지마다 `pageScript`로 다시 넣음).
 * 여는 곳: `더보기 › 영상 › 화질 필터`(목록·바둑판) + 전체화면 제어창 2줄의 `필터` 알약(사용자 요청).
 * 화질 개선(`VideoFx`)은 그대로 — 둘 다 켜면 겹쳐 걸린다(`video_filter.js`가 영상 filter에 제 몫만 덧붙이고 뺌).
 */
final class VideoFilter implements Feature {

    /** 계산만 (tests/VideoFilterCheck.java). ※ 안드로이드 클래스 넣지 말 것 */
    static final class Pure {
        private Pure() {
        }

        /** 순서 = 저장값 (바꾸지 말 것 — 폰에 저장된 번호). 7~10은 2.0.62에 아래에 더함 */
        static final String[] NAMES = {"원본", "80년대 비디오", "옛날 필름", "빛바랜 폴라로이드", "따뜻한 노을", "영화 같은 청록", "흑백",
                "80년대 미국 영화", "80년대 드라마", "깨끗한 흑백", "영화관 필름"};

        /** 강도 % — 0~150, 처음 100 (2.0.62) */
        static final int K_MAX = 150, K_DEFAULT = 100;

        static int clampK(int k) {
            return Math.max(0, Math.min(K_MAX, k));
        }

        /** 저장값 → 0(원본)~6, 모르는 값은 원본 */
        static int clamp(int n) {
            return n >= 1 && n < NAMES.length ? n : 0;
        }

        static String name(int n) {
            return NAMES[clamp(n)];
        }

        /** 4×5 색 행렬 (안드로이드 ColorMatrix와 같은 순서: R행·G행·B행·A행, 각 행 r g b a 더하기) */
        static float[] identity() {
            return new float[]{1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0};
        }

        /** after(before(x)) — CSS filter는 왼쪽부터 차례로 걸리므로 다음 것을 앞에 곱한다 */
        static float[] then(float[] before, float[] after) {
            float[] r = new float[20];
            for (int i = 0; i < 4; i++) {
                for (int j = 0; j < 5; j++) {
                    float s = j == 4 ? after[i * 5 + 4] : 0f;
                    for (int k = 0; k < 4; k++) s += after[i * 5 + k] * before[k * 5 + j];
                    r[i * 5 + j] = s;
                }
            }
            return r;
        }

        private static float[] m3(float a, float b, float c, float d, float e, float f, float g, float h, float i) {
            return new float[]{a, b, c, 0, 0, d, e, f, 0, 0, g, h, i, 0, 0, 0, 0, 0, 1, 0};
        }

        /** CSS saturate(s) — W3C Filter Effects 행렬 */
        static float[] saturate(float s) {
            return m3(0.213f + 0.787f * s, 0.715f - 0.715f * s, 0.072f - 0.072f * s,
                    0.213f - 0.213f * s, 0.715f + 0.285f * s, 0.072f - 0.072f * s,
                    0.213f - 0.213f * s, 0.715f - 0.715f * s, 0.072f + 0.928f * s);
        }

        static float[] grayscale(float g) {
            return saturate(1f - g);
        }

        static float[] sepia(float s) {
            float k = 1f - s;
            return m3(0.393f + 0.607f * k, 0.769f - 0.769f * k, 0.189f - 0.189f * k,
                    0.349f - 0.349f * k, 0.686f + 0.314f * k, 0.168f - 0.168f * k,
                    0.272f - 0.272f * k, 0.534f - 0.534f * k, 0.131f + 0.869f * k);
        }

        static float[] hueRotate(float deg) {
            double r = Math.toRadians(deg);
            float c = (float) Math.cos(r), s = (float) Math.sin(r);
            return m3(0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f,
                    0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f,
                    0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f);
        }

        /** contrast(c) — 0~255 색값 기준 (가운데 128 둘레로 늘이기) */
        static float[] contrast(float c) {
            float o = (0.5f - 0.5f * c) * 255f;
            return new float[]{c, 0, 0, 0, o, 0, c, 0, 0, o, 0, 0, c, 0, o, 0, 0, 0, 1, 0};
        }

        static float[] brightness(float b) {
            return m3(b, 0, 0, 0, b, 0, 0, 0, b);
        }

        /** 작은 그림용 색 행렬 — video_filter.js의 CSS filter와 같은 순서·값 (흐림 blur만 뺌) */
        static float[] look(int n) {
            float[] m = identity();
            switch (clamp(n)) {
                case 1:   // 2.0.62: 덜 진하게 (사용자: "너무 인위적")
                    m = then(m, saturate(1.25f));
                    m = then(m, contrast(1.05f));
                    m = then(m, brightness(1.03f));
                    m = then(m, hueRotate(-6f));
                    m = then(m, sepia(0.1f));
                    break;
                case 2:
                    m = then(m, sepia(0.4f));
                    m = then(m, contrast(1.1f));
                    m = then(m, saturate(0.85f));
                    break;
                case 3:
                    m = then(m, brightness(1.08f));
                    m = then(m, contrast(0.82f));
                    m = then(m, saturate(0.65f));
                    m = then(m, sepia(0.18f));
                    break;
                case 4:
                    m = then(m, sepia(0.25f));
                    m = then(m, saturate(1.45f));
                    m = then(m, hueRotate(-14f));
                    m = then(m, brightness(1.04f));
                    break;
                case 5:
                    m = then(m, contrast(1.2f));
                    m = then(m, saturate(1.1f));
                    break;
                case 6:
                    m = then(m, grayscale(1f));
                    m = then(m, contrast(1.25f));
                    break;
                case 7:   // 80년대 미국 영화 (2.0.62)
                    m = then(m, sepia(0.22f));
                    m = then(m, saturate(1.2f));
                    m = then(m, contrast(1.06f));
                    m = then(m, brightness(1.02f));
                    break;
                case 8:   // 80년대 드라마 (2.0.62)
                    m = then(m, brightness(1.06f));
                    m = then(m, contrast(0.86f));
                    m = then(m, saturate(1.15f));
                    m = then(m, hueRotate(-6f));
                    break;
                case 9:   // 깨끗한 흑백 (2.0.62) — 알갱이·비네트 없이
                    m = then(m, grayscale(1f));
                    m = then(m, contrast(1.05f));
                    break;
                case 10:  // 영화관 필름 (2.0.62)
                    m = then(m, contrast(1.12f));
                    m = then(m, saturate(1.08f));
                    m = then(m, sepia(0.08f));
                    m = then(m, brightness(0.98f));
                    break;
                default:
                    break;
            }
            return m;
        }

        /** 페이지에 넣을 호출 — 원본(0)이면 빈 글(새 페이지에 넣을 것 없음). pct = 강도 % (2.0.62) */
        static String call(int n, int pct) {
            int f = clamp(n);
            return f == 0 ? "" : "__mybFilter(" + f + "," + clampK(pct) + ");";
        }
    }

    private static final int THUMB_W = 320, THUMB_H = 180;

    private final MainActivity a;
    private TextView pill;
    private final Bitmap[] thumbs = new Bitmap[Pure.NAMES.length];

    VideoFilter(MainActivity a) {
        this.a = a;
    }

    int current() {
        return Pure.clamp(a.prefs.getInt(Prefs.VIDEO_FILTER, 0));
    }

    String name() {
        return Pure.name(current());
    }

    /** 필터마다 따로 기억한 강도 % (2.0.62, 처음 100) */
    int strength(int n) {
        return Pure.clampK(a.prefs.getInt(Prefs.VIDEO_FILTER_K + Pure.clamp(n), Pure.K_DEFAULT));
    }

    private void setStrength(int n, int pct) {
        a.prefs.edit().putInt(Prefs.VIDEO_FILTER_K + Pure.clamp(n), Pure.clampK(pct)).apply();
        int cur = current();
        if (cur == Pure.clamp(n) && cur > 0) push(cur);
        refreshPill();
    }

    /** 지금 페이지에 바로 */
    private void push(int f) {
        if (a.web == null || MainActivity.isHome(a.currentUrl)) return;
        if (f > 0) a.web.evaluateJavascript(Js.VIDEO_FILTER + Pure.call(f, strength(f)), null);
        else a.web.evaluateJavascript("window.__mybFilter&&__mybFilter(0);", null);
    }

    /** 새 페이지마다 (홈 제외) — 끌 때까지 유지 */
    @Override
    public String pageScript(String url) {
        if (MainActivity.isHome(url)) return "";
        String c = Pure.call(current(), strength(current()));
        return c.isEmpty() ? "" : Js.VIDEO_FILTER + c;
    }

    /** 고르기 — 저장하고 지금 페이지에 바로 */
    void set(int n) {
        int k = Pure.clamp(n);
        a.prefs.edit().putInt(Prefs.VIDEO_FILTER, k).apply();
        push(k);
        refreshPill();
    }

    // ------------------------------------------------------------------ 전체화면 제어창 알약

    /** 제어창 2줄 `필터` 알약 — 켜져 있으면 파란 글자 (2.0.61) */
    TextView buildPill() {
        pill = a.video.pill("필터");
        pill.setOnClickListener(v -> {
            a.video.holdListForList();   // 고르는 동안 제어창 3초 숨김 멈춤 (비율·배속 목록과 같은 길)
            showPicker(true);
        });
        refreshPill();
        return pill;
    }

    void refreshPill() {
        if (pill == null) return;
        pill.setTextColor(current() > 0 && strength(current()) > 0 ? 0xFF8AB4F8 : Color.WHITE);
        pill.setContentDescription("화질 필터: " + name());
    }

    // ------------------------------------------------------------------ 고르는 창

    /** 그림 6장 + 원본으로. fromControls면 닫힐 때 제어창 3초를 다시 센다 */
    void showPicker(boolean fromControls) {
        LinearLayout card = SheetUi.card(a, 24);
        card.setPadding(a.dp(16), a.dp(18), a.dp(16), a.dp(16));
        TextView title = new TextView(a);
        title.setText("화질 필터");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(a.color(R.color.on_surface));
        card.addView(title);
        TextView sub = SheetUi.caption(a, "고르면 바로 영상에 입혀져요 · 끌 때까지 계속");
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.bottomMargin = a.dp(12);
        card.addView(sub, sl);

        final View[] frames = new View[Pure.NAMES.length];
        final TextView[] labels = new TextView[Pure.NAMES.length];
        final Runnable repaint = () -> {
            int cur = current();
            for (int i = 1; i < frames.length; i++) {
                if (frames[i] == null) continue;
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(a.dp(12));
                g.setColor(Color.TRANSPARENT);
                g.setStroke(a.dp(i == cur ? 2 : 1), i == cur ? a.accent() : a.color(R.color.outline));
                frames[i].setBackground(g);
                labels[i].setTextColor(i == cur ? a.accent() : a.color(R.color.on_surface));
            }
        };
        LinearLayout row = null;
        for (int i = 1; i < Pure.NAMES.length; i++) {
            if ((i - 1) % 2 == 0) {
                row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                card.addView(row);
            }
            final int n = i;
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(a.dp(4), a.dp(4), a.dp(4), a.dp(8));
            FrameLayout frame = new FrameLayout(a);
            frame.setPadding(a.dp(3), a.dp(3), a.dp(3), a.dp(3));
            ImageView img = new ImageView(a);
            img.setImageBitmap(thumb(n));
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setAdjustViewBounds(true);
            img.setClipToOutline(true);
            GradientDrawable clip = new GradientDrawable();
            clip.setCornerRadius(a.dp(9));
            img.setBackground(clip);
            frame.addView(img, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            cell.addView(frame, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView lb = new TextView(a);
            lb.setText(Pure.NAMES[n]);
            lb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            lb.setGravity(Gravity.CENTER);
            lb.setSingleLine(true);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ll.topMargin = a.dp(5);
            cell.addView(lb, ll);
            cell.setContentDescription(Pure.NAMES[n] + " 필터");
            // 누름은 아래에서 강도 막대까지 함께 맞추는 repaintAll로 단다 (2.0.62)
            frames[n] = frame;
            labels[n] = lb;
            row.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        // 2.0.62: 강도 막대 — 지금 고른 필터의 강도(필터마다 따로 기억), 움직이는 대로 바로
        LinearLayout kRow = new LinearLayout(a);
        kRow.setOrientation(LinearLayout.HORIZONTAL);
        kRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView kName = new TextView(a);
        kName.setText("강도");
        kName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        kName.setTextColor(a.color(R.color.on_surface));
        kRow.addView(kName);
        final SeekBar bar = new SeekBar(a);
        bar.setMax(Pure.K_MAX);
        bar.setProgressTintList(ColorStateList.valueOf(a.accent()));
        bar.setThumbTintList(ColorStateList.valueOf(a.accent()));
        kRow.addView(bar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView kVal = new TextView(a);
        kVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        kVal.setTextColor(a.color(R.color.on_surface_variant));
        kVal.setMinWidth(a.dp(44));
        kVal.setGravity(Gravity.END);
        kRow.addView(kVal);
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        kl.topMargin = a.dp(6);
        card.addView(kRow, kl);
        final Runnable syncBar = () -> {
            int cur = current();
            boolean on = cur > 0;
            int pct = on ? strength(cur) : Pure.K_DEFAULT;
            bar.setProgress(pct);
            bar.setEnabled(on);
            kRow.setAlpha(on ? 1f : 0.4f);
            kVal.setText(on ? pct + "%" : "—");
        };
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (!fromUser || current() == 0) return;
                kVal.setText(p + "%");
                setStrength(current(), p);
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        final Runnable repaintAll = () -> {
            repaint.run();
            syncBar.run();
        };
        for (int i = 1; i < frames.length; i++) {
            final int n = i;
            ((View) frames[i].getParent()).setOnClickListener(v -> {
                set(n);
                repaintAll.run();
            });
        }
        repaintAll.run();

        final Dialog[] dlg = new Dialog[1];
        TextView orig = SheetUi.button(a, "원본으로 (필터 끄기)", a.color(R.color.surface_variant),
                a.color(R.color.on_surface), v -> {
                    set(0);
                    repaintAll.run();
                    a.toast("필터를 껐어요");
                });
        orig.setPadding(0, a.dp(12), 0, a.dp(12));
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ol.topMargin = a.dp(8);
        card.addView(orig, ol);

        dlg[0] = SheetUi.cardDialog(a, card);
        if (fromControls) dlg[0].setOnDismissListener(d -> a.video.releaseListAfterList());
        dlg[0].show();
    }

    /** 같은 장면에 필터를 씌운 작은 그림 (처음 한 번만 그리고 기억) */
    private Bitmap thumb(int n) {
        if (thumbs[n] != null) return thumbs[n];
        Bitmap base = Bitmap.createBitmap(THUMB_W, THUMB_H, Bitmap.Config.ARGB_8888);
        drawScene(new Canvas(base));
        Bitmap out = Bitmap.createBitmap(THUMB_W, THUMB_H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(Pure.look(n))));
        c.drawBitmap(base, 0, 0, p);
        base.recycle();
        overlays(c, n);
        thumbs[n] = out;
        return out;
    }

    /** 시안과 같은 장면 — 하늘·해·구름·언덕·집·나무·호수 (160×90 좌표를 2배로) */
    private static void drawScene(Canvas c) {
        c.scale(2f, 2f);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        c.drawColor(0xFF8EC5E8);
        p.setColor(0xFFFFD36B);
        c.drawCircle(118, 26, 11, p);
        p.setColor(Color.WHITE);
        c.drawCircle(30, 22, 3, p);
        c.drawCircle(35, 21, 4, p);
        c.drawCircle(40, 22, 3, p);
        Path far = new Path();
        far.moveTo(0, 58);
        far.quadTo(30, 38, 60, 52);
        far.quadTo(90, 60, 120, 46);
        far.quadTo(140, 40, 160, 50);
        far.lineTo(160, 90);
        far.lineTo(0, 90);
        far.close();
        p.setColor(0xFF6AA56A);
        c.drawPath(far, p);
        Path near = new Path();
        near.moveTo(0, 70);
        near.quadTo(40, 56, 80, 66);
        near.quadTo(120, 72, 160, 62);
        near.lineTo(160, 90);
        near.lineTo(0, 90);
        near.close();
        p.setColor(0xFF3F7F4A);
        c.drawPath(near, p);
        p.setColor(0xFF5B8FB0);
        c.drawRect(0, 74, 160, 90, p);
        p.setColor(0xFFF3E9DC);
        c.drawRect(34, 52, 52, 66, p);
        Path roof = new Path();
        roof.moveTo(31, 53);
        roof.lineTo(43, 44);
        roof.lineTo(55, 53);
        roof.close();
        p.setColor(0xFFC4553B);
        c.drawPath(roof, p);
        p.setColor(0xFF7A4A2A);
        c.drawRect(41, 58, 46, 66, p);
        p.setColor(0xFF5A3A22);
        c.drawRect(69, 60, 71, 67, p);
        p.setColor(0xFF2F6B3A);
        c.drawCircle(70, 56, 6, p);
    }

    /** 줄무늬·알갱이·비네트·색 막 — video_filter.js의 겹친 층과 같은 느낌 */
    private static void overlays(Canvas c, int n) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        switch (n) {
            case 1:   // 2.0.62: 옅은 줄 + 테이프 노이즈 + 트래킹 띠 (덜 인위적)
                grain(c, 0x40);
                p.setColor(0x12000000);
                for (int y = 0; y < THUMB_H; y += 3) c.drawRect(0, y, THUMB_W, y + 1, p);
                p.setColor(0x12FFFFFF);
                c.drawRect(0, THUMB_H * 0.62f, THUMB_W, THUMB_H * 0.69f, p);
                vignette(c, 0x66000000);
                break;
            case 2:
                grain(c, 0x30);
                vignette(c, 0x99281400);
                break;
            case 3:
                p.setColor(0x38FFECD2);
                c.drawRect(0, 0, THUMB_W, THUMB_H, p);
                break;
            case 4:
                p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.MULTIPLY));
                p.setColor(0x29FF8232);
                c.drawRect(0, 0, THUMB_W, THUMB_H, p);
                p.setXfermode(null);
                p.setColor(0x1FFFBE78);
                c.drawRect(0, 0, THUMB_W, THUMB_H, p);
                break;
            case 5:
                p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.OVERLAY));
                p.setColor(0x520096A0);
                c.drawRect(0, 0, THUMB_W, THUMB_H, p);
                p.setXfermode(null);
                vignette(c, 0x80001E28);
                break;
            case 6:
                grain(c, 0x30);
                break;
            case 7:   // 80년대 미국 영화 (2.0.62)
                grain(c, 0x28);
                p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
                p.setColor(0x1AFFAA5A);
                c.drawRect(0, 0, THUMB_W, THUMB_H, p);
                p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.LIGHTEN));
                p.setColor(0x1A28190F);
                c.drawRect(0, 0, THUMB_W, THUMB_H, p);
                p.setXfermode(null);
                vignette(c, 0x731E0F00);
                break;
            case 10:  // 영화관 필름 (2.0.62)
                grain(c, 0x22);
                p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
                p.setColor(0x0FFFC896);
                c.drawRect(0, 0, THUMB_W, THUMB_H, p);
                p.setXfermode(null);
                vignette(c, 0x59000000);
                break;
            case 8:   // 80년대 드라마 (2.0.62)
                p.setColor(0x24FFE1EB);
                c.drawRect(0, 0, THUMB_W, THUMB_H, p);
                p.setColor(0x14000000);
                for (int y = 0; y < THUMB_H; y += 3) c.drawRect(0, y, THUMB_W, y + 1, p);
                vignette(c, 0x40000000);
                break;
            default:
                break;
        }
    }

    private static void vignette(Canvas c, int edge) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float r = (float) Math.hypot(THUMB_W / 2.0, THUMB_H / 2.0);
        p.setShader(new RadialGradient(THUMB_W / 2f, THUMB_H / 2f, r,
                new int[]{0x00000000, 0x00000000, edge}, new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, THUMB_W, THUMB_H, p);
    }

    private static void grain(Canvas c, int alpha) {
        Paint p = new Paint();
        Random r = new Random(7);   // 같은 그림이 나오게 고정 씨앗
        for (int i = 0; i < 2600; i++) {
            int g = r.nextBoolean() ? 255 : 0;
            p.setColor(Color.argb(alpha, g, g, g));
            float x = r.nextInt(THUMB_W), y = r.nextInt(THUMB_H);
            c.drawRect(x, y, x + 1.5f, y + 1.5f, p);
        }
    }
}
