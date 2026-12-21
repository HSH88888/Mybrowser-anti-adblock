package com.hsh.mybrowser;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;

import java.util.Random;

/**
 * 누아르 테마의 가죽결 바탕 (2.0.72) — 그림 파일 없이 코드로 그린다(APK 크기 그대로).
 * 포커스폰 누아르(Theme.kt `leather`)와 같은 방법: 96칸짜리 조각 하나를 화면 밀도에 맞춰 한 번만 그려 두고
 * 바둑판처럼 반복해서 깐다. 씨앗을 고정해 늘 같은 무늬가 나온다.
 *
 * <p>기능 도우미가 아니다 (Feature 아님) — ThemeHelper·SheetUi·MenuGrid가 누아르일 때만 부른다.
 * 화이트·다크에서는 한 번도 불리지 않는다.
 */
final class Leather {

    private Leather() {
    }

    /** 조각 크기 (dp) */
    static final int TILE_DP = 96;

    private static Bitmap tile;
    private static int tilePx;

    // ------------------------------------------------------------------ 스티치 (바느질 선, 2.0.73)

    /** 스티치 모양: 안쪽 둥근 네모 · 아래 끝 가로 한 줄 · 위 끝 가로 한 줄 */
    static final int STITCH_RECT = 0, STITCH_BOTTOM = 1, STITCH_TOP = 2;

    /**
     * 스티치를 그릴지 — 누아르 + 스위치 켜짐(Prefs.NOIR_STITCH, 기본 켬).
     * 화이트·다크에서는 늘 false라 그쪽 화면은 한 줄도 달라지지 않는다.
     */
    static boolean stitchOn(MainActivity a) {
        return a.noir() && a.prefs.getBoolean(Prefs.NOIR_STITCH, true);
    }

    /** 바탕 위에 스티치를 얹는다 (꺼져 있으면 바탕 그대로) */
    static Drawable withStitch(MainActivity a, Drawable base, int shape, float insetDp, float cornerDp) {
        if (!stitchOn(a)) return base;
        return new LayerDrawable(new Drawable[]{base, new Stitch(a, shape, insetDp, cornerDp)});
    }

    /**
     * 바느질 선 — 포커스폰 누아르(Theme.kt leatherBg)와 같은 실: 점선(땀 5dp · 틈 3.5dp),
     * 아래로 0.8dp 비낀 검은 실 그림자 위에 둥근 끝의 회색 실(#6A6A6A).
     * 크기는 그릴 때마다 bounds에서 다시 잰다(폴드 접기·펴기·회전에도 맞음).
     */
    static final class Stitch extends Drawable {
        private final int shape;
        private final float inset, corner, dy;
        private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thread = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Stitch(MainActivity a, int shape, float insetDp, float cornerDp) {
            this.shape = shape;
            float d = a.getResources().getDisplayMetrics().density;
            inset = insetDp * d;
            corner = cornerDp * d;
            dy = 0.8f * d;
            DashPathEffect dash = new DashPathEffect(new float[]{5f * d, 3.5f * d}, 0);
            shadow.setStyle(Paint.Style.STROKE);
            shadow.setStrokeWidth(1.8f * d);
            shadow.setColor(Color.argb(178, 0, 0, 0));
            shadow.setPathEffect(dash);
            thread.setStyle(Paint.Style.STROKE);
            thread.setStrokeWidth(1.2f * d);
            thread.setStrokeCap(Paint.Cap.ROUND);
            thread.setColor(0xFF6A6A6A);
            thread.setPathEffect(dash);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.width() <= 2 * inset || b.height() <= 2 * inset) return;   // 너무 작으면 그리지 않음
            if (shape == STITCH_RECT) {
                r.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
                c.save();
                c.translate(0, dy);
                c.drawRoundRect(r, corner, corner, shadow);
                c.restore();
                c.drawRoundRect(r, corner, corner, thread);
            } else {
                float y = shape == STITCH_BOTTOM ? b.bottom - inset : b.top + inset;
                c.drawLine(b.left + inset, y + dy, b.right - inset, y + dy, shadow);
                c.drawLine(b.left + inset, y, b.right - inset, y, thread);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            thread.setAlpha(alpha);
            shadow.setAlpha(Math.min(178, alpha));
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            thread.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** 반복되는 가죽결 바탕 (뷰마다 새 Drawable — 같은 조각 그림을 나눠 쓴다) */
    static Drawable background(MainActivity a) {
        BitmapDrawable d = new BitmapDrawable(a.getResources(), tile(a.dp(TILE_DP)));
        d.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        // 위에서 비치는 옅은 빛 (가죽 광택)
        GradientDrawable gloss = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.argb(13, 255, 255, 255), Color.TRANSPARENT, Color.TRANSPARENT});
        return new LayerDrawable(new Drawable[]{d, gloss});
    }

    /** 가죽결 바탕 + 은색 테두리 한 줄 (모서리 거의 직각) + 스티치 — 카드 창 */
    static Drawable card(MainActivity a) {
        return card(a, 6);
    }

    /** 스티치 안쪽 간격을 정해서 — 더보기 카드는 바둑판 칸이 가장자리 8dp에 있어 4dp (2.0.73) */
    static Drawable card(MainActivity a, float stitchInsetDp) {
        GradientDrawable edge = new GradientDrawable();
        edge.setColor(Color.TRANSPARENT);
        edge.setCornerRadius(a.dp(2));
        edge.setStroke(Math.max(1, a.dp(1)), UiTheme.SILVER);
        // 2.0.73: 은색 테두리 안쪽 6dp에 둥근 스티치 (스위치로 끌 수 있음)
        return withStitch(a, new LayerDrawable(new Drawable[]{background(a), edge}), STITCH_RECT, stitchInsetDp, 4);
    }

    /** 조각 그림 (같은 크기면 다시 그리지 않음) */
    static synchronized Bitmap tile(int px) {
        px = Math.max(TILE_DP, px);
        if (tile != null && tilePx == px && !tile.isRecycled()) return tile;
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        float u = px / (float) TILE_DP;
        cv.scale(u, u);
        float t = TILE_DP;
        float k = 0.7f;   // 세기: 은은하게
        Random r = new Random(11);
        cv.drawColor(0xFF070707);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // 1) 가죽 굴곡: 부드러운 큰 얼룩 (가장자리에 걸리면 반대편에도 그려 이음매가 없다)
        for (int n = 0; n < 160; n++) {
            float x = r.nextFloat() * t, y = r.nextFloat() * t, rad = 3f + r.nextFloat() * 9f;
            boolean light = r.nextBoolean();
            int c = argb(light ? 0.025f * k : 0.35f * k, light);
            for (float dx = -t; dx <= t; dx += t) {
                for (float dy = -t; dy <= t; dy += t) {
                    p.setShader(new RadialGradient(x + dx, y + dy, rad, c, 0, Shader.TileMode.CLAMP));
                    cv.drawCircle(x + dx, y + dy, rad, p);
                }
            }
        }
        p.setShader(null);
        // 2) 눌러 찍은 대각 격자: 어두운 홈 + 한쪽 가장자리의 옅은 빛
        p.setStyle(Paint.Style.STROKE);
        float step = t / 16;
        for (int dir = 1; dir >= -1; dir -= 2) {
            for (float i = -t; i < 2 * t; i += step) {
                line(cv, p, r, t, dir, i, argb(0.55f * k, false), 0.9f, 0f);
                line(cv, p, r, t, dir, i, argb((0.03f + r.nextFloat() * 0.035f) * k, true), 0.5f, 0.8f);
            }
        }
        // 3) 아주 고운 알갱이
        p.setStyle(Paint.Style.FILL);
        int grains = (int) (t * t / 3);
        for (int n = 0; n < grains; n++) {
            float x = r.nextFloat() * t, y = r.nextFloat() * t;
            p.setColor(r.nextBoolean() ? argb(0.04f * k, true) : argb(0.4f * k, false));
            cv.drawRect(x, y, x + 0.5f, y + 0.5f, p);
        }
        tile = bmp;
        tilePx = px;
        return bmp;
    }

    private static void line(Canvas cv, Paint p, Random r, float t, int dir, float i, int color, float w, float off) {
        p.setColor(color);
        p.setStrokeWidth(w);
        Path path = new Path();
        boolean first = true;
        for (float x = -t; x <= 2 * t; x += t / 8) {
            float y = (dir > 0 ? x - i : -x + i + t) + off + (r.nextFloat() - .5f) * 0.5f;
            if (first) path.moveTo(x, y);
            else path.lineTo(x, y);
            first = false;
        }
        cv.drawPath(path, p);
    }

    private static int argb(float alpha, boolean white) {
        int al = (int) (Math.max(0f, Math.min(1f, alpha)) * 255);
        int v = white ? 255 : 0;
        return Color.argb(al, v, v, v);
    }
}
