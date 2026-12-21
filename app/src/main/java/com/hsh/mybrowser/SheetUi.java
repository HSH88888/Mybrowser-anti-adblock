package com.hsh.mybrowser;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 메뉴·창의 공통 모양 — 둥근 카드(1.0.90)와 그 안의 줄.
 * AndroidX가 없어 카드 창도 android.app.Dialog + Window로 직접 만든다.
 * 화면 코드가 아니라 모양 도구이므로 기능(Feature)이 아니다 — MainActivity에 필드로 두지 말 것.
 *
 * 쓰는 법 (화면 가운데 둥근 카드):
 *   LinearLayout card = SheetUi.card(a, 24);          // 둥근 모서리·테두리·그림자·패딩
 *   card.addView(SheetUi.heading(a, "제목", 17));
 *   card.addView(SheetUi.buttons(a, "취소", v -> d.dismiss(), "추가", a.accent(), a.onAccent(), v -> …));
 *   Dialog d = SheetUi.cardDialog(a, card);            // 폭 = 화면폭−32dp(최대 380dp), 가운데
 *   d.show(); SheetUi.capCard(a, card, sc);            // 목록이 있으면 높이 제한
 * 카드 창 폭을 반드시 cardWidth()/cardDialog()로 잡아야 폴드 커버 화면(약 344dp)에서 좌우가 잘리지 않는다.
 *
 * <p>※ 1.0.101: 아래에서 올라오던 박스 시트(column·head·dialog·cap·dragToClose·choices)는 없앴다.
 * 더보기 하위 목록은 `BrowserMenu` 팝업 카드 안에서 전환(드릴다운)하고, 고르기 창은 이 파일의
 * `cardDialog` 둥근 카드를 쓴다 — 화면 전체가 같은 모양이 되게. (시트를 다시 만들지 말 것)
 */
final class SheetUi {
    private SheetUi() {
    }

    /** 카드 창의 최대 폭(dp) — 폴드 커버 화면에서도 좌우가 잘리지 않는 값 */
    static final float CARD_MAX_DP = 380f;

    /** 무엇을 할지 묻는 카드(이동·추가)에서 쓰는 버튼 높이 */
    static final int BUTTON_H = 48;

    // ------------------------------------------------------------------ 틀

    /** 라운드 사각형 (아이콘 배경·칩) */
    static GradientDrawable round(MainActivity a, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(a.dp(radiusDp));
        return g;
    }

    /** 그룹 머리줄 (도구 / 화면·소리 / 재생 …) — 왼쪽 여백은 목록 줄과 맞춘다 */
    static TextView section(MainActivity a, String title) {
        return section(a, title, 20);
    }

    /** 그룹 머리줄 — 카드(안쪽 패딩 20dp) 안에서는 leftDp=0 으로 제목과 줄을 맞춘다 */
    static TextView section(MainActivity a, String title, int leftDp) {
        TextView t = new TextView(a);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setTextColor(a.color(R.color.on_surface_variant));
        t.setLetterSpacing(0.06f);
        t.setPadding(a.dp(leftDp), a.dp(14), 0, a.dp(4));
        return t;
    }

    /** 목록을 담는 스크롤 (넘치면 스크롤, 아니면 내용만큼) */
    static ScrollView scroll(MainActivity a, LinearLayout body) {
        ScrollView sc = new ScrollView(a);
        sc.setFillViewport(false);
        sc.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sc;
    }

    static LinearLayout body(MainActivity a) {
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        return body;
    }

    /** 1dp 구분선 */
    static View line(MainActivity a) {
        View v = new View(a);
        v.setBackgroundColor(a.color(R.color.outline));
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return v;
    }

    /**
     * 한 줄: 아이콘(선택) · 제목 · 요약(선택) · ›(선택).
     * click 이 있으면 누를 수 있고 48dp 이상의 터치 영역을 가진다.
     */
    static LinearLayout row(MainActivity a, int iconRes, String title, String summary,
                            boolean chevron, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(a.dp(52));
        r.setPadding(a.dp(16), a.dp(4), a.dp(12), a.dp(4));
        TypedValue tv = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        r.setBackgroundResource(tv.resourceId);
        if (iconRes != 0) {
            ImageView ic = new ImageView(a);
            ic.setImageResource(iconRes);
            ic.setColorFilter(a.color(R.color.on_surface_variant));
            ic.setScaleType(ImageView.ScaleType.CENTER);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(a.dp(24), a.dp(24));
            ilp.rightMargin = a.dp(14);
            r.addView(ic, ilp);
        }
        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(a);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setTextColor(a.color(R.color.on_surface));
        texts.addView(t);
        if (summary != null && !summary.isEmpty()) {
            TextView s = new TextView(a);
            s.setText(summary);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            s.setTextColor(a.color(R.color.on_surface_variant));
            s.setPadding(0, a.dp(1), 0, 0);
            texts.addView(s);
        }
        r.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (chevron) {
            ImageView ch = new ImageView(a);
            ch.setImageResource(R.drawable.ic_chevron);
            ch.setColorFilter(a.color(R.color.on_surface_variant));
            ch.setScaleType(ImageView.ScaleType.CENTER);
            r.addView(ch, new LinearLayout.LayoutParams(a.dp(20), a.dp(20)));
        }
        if (click != null) r.setOnClickListener(click);
        return r;
    }

    /**
     * row()가 만든 줄의 요약 글자 — 토글을 그 자리에서 켜고 끌 때 요약도 함께 고치려고.
     * (아이콘·제목·스위치뿐인 줄이면 null)
     */
    static TextView summaryOf(LinearLayout row) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View c = row.getChildAt(i);
            if (!(c instanceof LinearLayout)) continue;
            LinearLayout texts = (LinearLayout) c;
            if (texts.getChildCount() > 1 && texts.getChildAt(1) instanceof TextView) {
                return (TextView) texts.getChildAt(1);
            }
        }
        return null;
    }

    /** 켜짐/꺼짐 스위치 (줄 전체를 누르면 바뀌게 — 줄에 click을 달 것) */
    static Switch toggle(MainActivity a, boolean on) {
        Switch s = new Switch(a);
        s.setChecked(on);
        s.setClickable(false);
        s.setFocusable(false);
        s.setContentDescription("");
        return s;
    }

    /** 지금 고른 값 표시 (✓) — 고르기 목록에서 */
    static ImageView check(MainActivity a, boolean on) {
        ImageView c = new ImageView(a);
        c.setImageResource(R.drawable.ic_check);
        c.setColorFilter(a.color(R.color.on_surface_variant));
        c.setScaleType(ImageView.ScaleType.CENTER);
        c.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        return c;
    }

    // ------------------------------------------------------------------ 둥근 카드 창 (1.0.90)

    /**
     * 카드 창의 폭 = min(화면폭 − 32dp, 380dp).
     * 폴드8 전면 커버(약 344dp)처럼 좁은 화면에서도 좌우가 잘리지 않게 모든 커스텀 창은 이 값을 쓴다.
     */
    static int cardWidth(MainActivity a) {
        return cardWidth(a, CARD_MAX_DP);
    }

    static int cardWidth(MainActivity a, float maxDp) {
        int screen = a.getResources().getDisplayMetrics().widthPixels;
        return Math.min(screen - a.dp(32), a.dp(maxDp));
    }

    /** 둥근 카드 바탕 (24~26dp · 1dp 테두리 · 그림자 · 넉넉한 패딩) */
    static LinearLayout card(MainActivity a, float radiusDp) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        if (a.noir()) {
            // 2.0.72 누아르: 가죽결 바탕 + 은색 테두리 한 줄, 모서리 거의 직각 (크기·여백은 그대로)
            box.setBackground(Leather.card(a));
        } else {
            GradientDrawable g = new GradientDrawable();
            g.setColor(a.color(R.color.surface));
            g.setCornerRadius(a.dp(radiusDp));
            g.setStroke(Math.max(1, a.dp(1)), a.color(R.color.outline));
            box.setBackground(g);
        }
        box.setElevation(a.dp(14));
        box.setPadding(a.dp(20), a.dp(20), a.dp(20), a.dp(18));
        return box;
    }

    /**
     * 화면 가운데에 뜨는 둥근 카드 창 (딤 0.42 · 폭 cardWidth() · 그림자 여백 · 키보드가 올라와도 스크롤).
     * 카드에는 `card(a, 반지름)`으로 만든 것을 넣는다 — 폭은 여기서 정하므로 카드에 폭을 주지 말 것.
     */
    static Dialog cardDialog(MainActivity a, View card) {
        return cardDialog(a, card, CARD_MAX_DP);
    }

    /** 카드 창의 최대 폭을 직접 정할 때 (폴더 팝업 = 360dp) */
    static Dialog cardDialog(MainActivity a, View card, float maxDp) {
        // 그림자가 창 가장자리에서 잘리지 않게 둘레에 여백을 두고, 그 안을 스크롤로 감싼다
        // (키보드가 올라와 화면이 짧아져도 카드 위쪽이 잘리지 않고 스크롤된다)
        ScrollView sc = new ScrollView(a);
        sc.setFillViewport(false);
        sc.setClipToPadding(false);
        sc.setVerticalScrollBarEnabled(false);
        sc.addView(card, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout wrap = new FrameLayout(a);
        wrap.setPadding(a.dp(10), a.dp(10), a.dp(10), a.dp(10));
        wrap.addView(sc, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(wrap);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.CENTER);
            w.setLayout(cardWidth(a, maxDp) + a.dp(20), ViewGroup.LayoutParams.WRAP_CONTENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.42f;
            w.setAttributes(lp);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        d.setCanceledOnTouchOutside(true);
        return d;
    }

    /** 카드 창의 폭을 지금 화면에 맞춰 다시 잡는다 (폴드 펴기·접기 — 화면을 다시 만들지 않으므로) */
    static void relayout(Dialog d, MainActivity a) {
        relayout(d, a, CARD_MAX_DP);
    }

    static void relayout(Dialog d, MainActivity a, float maxDp) {
        Window w = d == null ? null : d.getWindow();
        if (w != null) w.setLayout(cardWidth(a, maxDp) + a.dp(20), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** 카드 안 목록이 화면 높이의 76%를 넘지 않게 (넘으면 카드 안에서 스크롤) */
    static void capCard(MainActivity a, LinearLayout card, ScrollView scroll) {
        capCard(a, card, scroll, 0);
    }

    private static void capCard(MainActivity a, LinearLayout card, ScrollView scroll, int tries) {
        if (card == null || scroll == null) return;
        card.post(() -> {
            // d.show() 직후에는 아직 측정 전(높이 0)일 수 있다 → 그러면 잠깐 뒤에 다시 (높이 0으로 깔리지 않게)
            if (card.getMeasuredHeight() == 0 && tries < 8) {
                card.postDelayed(() -> capCard(a, card, scroll, tries + 1), 50);
                return;
            }
            int screen = a.getResources().getDisplayMetrics().heightPixels;
            int max = (int) (screen * 0.76f);
            int fixed = 0;
            for (int i = 0; i < card.getChildCount(); i++) {
                View c = card.getChildAt(i);
                if (c == scroll) continue;
                fixed += c.getMeasuredHeight();
                ViewGroup.LayoutParams lp = c.getLayoutParams();
                if (lp instanceof LinearLayout.LayoutParams) {
                    fixed += ((LinearLayout.LayoutParams) lp).topMargin
                            + ((LinearLayout.LayoutParams) lp).bottomMargin;
                }
            }
            int content = 0;
            if (scroll.getChildCount() > 0) content = scroll.getChildAt(0).getMeasuredHeight();
            int want = Math.min(content, Math.max(a.dp(120), max - fixed));
            ViewGroup.LayoutParams lp = scroll.getLayoutParams();
            if (lp.height != want) {
                lp.height = want;
                scroll.setLayoutParams(lp);
            }
        });
    }

    /** 카드 안 제목 글자 */
    static TextView heading(MainActivity a, String text, float sp) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setTextColor(a.color(R.color.on_surface));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    /** 카드 안 작은 설명 (도메인·한 줄 안내) */
    static TextView caption(MainActivity a, String text) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t.setTextColor(a.color(R.color.on_surface_variant));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    /** 카드 안 묻는 말 ("바로가기에 추가할까요?") */
    static TextView askText(MainActivity a, String text) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        t.setTextColor(a.color(R.color.on_surface));
        t.setLineSpacing(a.dp(3), 1f);
        return t;
    }

    /** 둥근 사이트 배지 — 파비콘(받아지면) 또는 첫 글자. 크기는 dp. */
    static FrameLayout badge(MainActivity a, int sizeDp, String name, String url) {
        FrameLayout box = new FrameLayout(a);
        GradientDrawable g = round(a, a.color(R.color.surface_variant), Math.max(10, sizeDp * 0.3f));
        box.setBackground(g);
        TextView letter = new TextView(a);
        letter.setText(ShortcutFolderStore.Pure.initial(name, url));
        letter.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(12, sizeDp * 0.4f));
        letter.setTypeface(Typeface.DEFAULT_BOLD);
        letter.setTextColor(a.color(R.color.on_surface));
        letter.setGravity(Gravity.CENTER);
        box.addView(letter, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        String host = ShortcutFolderStore.Pure.host(url);
        if (!host.isEmpty()) {
            ImageView img = new ImageView(a);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setClipToOutline(true);
            img.setBackground(round(a, Color.WHITE, Math.max(10, sizeDp * 0.3f)));
            img.setVisibility(View.INVISIBLE);
            box.addView(img, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            loadFavicon(img, letter, host);
        }
        return box;
    }

    /** 파비콘을 백그라운드에서 받아 배지에 채운다 (못 받으면 첫 글자 그대로 — 조용히) */
    private static final ExecutorService ICONS = Executors.newFixedThreadPool(2);
    /** 받은 파비콘 LRU 캐시 (최대 128개 — 메모리 무한 증가 방지) */
    private static final android.util.LruCache<String, Bitmap> ICON_CACHE = new android.util.LruCache<>(128);
    /** 실패한 호스트는 5분 뒤 다시 시도할 수 있게 시각만 기록 */
    private static final java.util.Map<String, Long> ICON_FAILED = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long ICON_FAIL_TTL_MS = 5 * 60 * 1000L;

    private static void showIcon(final java.lang.ref.WeakReference<ImageView> imgRef,
                                 final java.lang.ref.WeakReference<TextView> letterRef, Bitmap b) {
        ImageView img = imgRef.get();
        if (img == null) return;
        img.post(() -> {
            ImageView iv = imgRef.get();
            TextView tv = letterRef.get();
            if (iv == null || tv == null) return;
            iv.setImageBitmap(b);
            iv.setVisibility(View.VISIBLE);
            tv.setVisibility(View.GONE);
        });
    }

    private static void loadFavicon(final ImageView img, final TextView letter, final String host) {
        final java.lang.ref.WeakReference<ImageView> imgRef = new java.lang.ref.WeakReference<>(img);
        final java.lang.ref.WeakReference<TextView> letterRef = new java.lang.ref.WeakReference<>(letter);
        Bitmap cached = ICON_CACHE.get(host);
        if (cached != null) {
            showIcon(imgRef, letterRef, cached);
            return;
        }
        Long failedAt = ICON_FAILED.get(host);
        if (failedAt != null && System.currentTimeMillis() - failedAt < ICON_FAIL_TTL_MS) return;
        ICONS.execute(() -> {
            if (imgRef.get() == null) return;
            final Bitmap b = fetchIcon(host);
            if (b == null) {
                ICON_FAILED.put(host, System.currentTimeMillis());
                return;
            }
            ICON_FAILED.remove(host);
            ICON_CACHE.put(host, b);
            showIcon(imgRef, letterRef, b);
        });
    }

    /** 2.0.82: 주소창 즐겨찾기 드롭다운(AddressShortcutDrop)도 같은 파비콘 캐시를 쓴다 */
    static Bitmap cachedIcon(String host) {
        return host == null ? null : ICON_CACHE.get(host);
    }

    static boolean iconRecentlyFailed(String host) {
        if (host == null) return false;
        Long t = ICON_FAILED.get(host);
        return t != null && System.currentTimeMillis() - t < ICON_FAIL_TTL_MS;
    }

    static void rememberIcon(String host, Bitmap b) {
        if (host == null || b == null) return;
        ICON_FAILED.remove(host);
        ICON_CACHE.put(host, b);
    }

    static void markIconFailed(String host) {
        if (host != null) ICON_FAILED.put(host, System.currentTimeMillis());
    }

    /** 파비콘을 백그라운드에서 받는다 (못 받으면 null) — 드롭다운은 재활용 칸 보호를 위해 직접 부른다 */
    static Bitmap fetchIconFor(String host) {
        return fetchIcon(host);
    }

    private static Bitmap fetchIcon(String host) {
        HttpURLConnection c = null;
        try {
            URL u = new URL("https://www.google.com/s2/favicons?sz=64&domain="
                    + java.net.URLEncoder.encode(host, "UTF-8"));
            c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(4000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36");
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) return null;
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 300000) break;
            }
            in.close();
            byte[] data = out.toByteArray();
            Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length);
            return b != null && b.getWidth() >= 16 ? b : null;
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** 둥근 버튼 하나 (글자만) */
    static TextView button(MainActivity a, String label, int bg, int fg, View.OnClickListener click) {
        TextView b = new TextView(a);
        b.setText(label);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(b.getTypeface(), Typeface.BOLD);
        b.setTextColor(fg);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setBackground(round(a, bg, 14));
        b.setOnClickListener(click);
        return b;
    }

    /** [취소] [확인] 50:50 나란한 둥근 버튼 묶음 (화면이 좁아도 오른쪽이 잘리지 않게 가중치로 나눔) */
    static LinearLayout buttons(MainActivity a, String cancelLabel, View.OnClickListener onCancel,
                                String okLabel, int okBg, int okFg, View.OnClickListener onOk) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = button(a, cancelLabel, a.color(R.color.surface_variant),
                a.color(R.color.on_surface), onCancel);
        TextView ok = button(a, okLabel, okBg, okFg, onOk);
        LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(0, a.dp(BUTTON_H), 1f);
        c1.rightMargin = a.dp(5);
        LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(0, a.dp(BUTTON_H), 1f);
        c2.leftMargin = a.dp(5);
        row.addView(cancel, c1);
        row.addView(ok, c2);
        return row;
    }

    /** 카드 안 고르기 한 줄 (✓ 표시) — 1.0.101: 아래 시트의 고르기 목록 대신 카드가 쓴다 */
    static LinearLayout cardChoice(MainActivity a, String label, boolean checked, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(a.dp(48));
        r.setPadding(a.dp(12), a.dp(4), a.dp(12), a.dp(4));
        TypedValue tv = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        r.setBackgroundResource(tv.resourceId);
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setTextColor(a.color(R.color.on_surface));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(check(a, checked), new LinearLayout.LayoutParams(a.dp(24), a.dp(24)));
        if (click != null) r.setOnClickListener(click);
        return r;
    }

    /** 카드 안 한 줄 (메뉴 목록) */
    static LinearLayout cardRow(MainActivity a, String title, String summary, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(a.dp(46));
        r.setPadding(a.dp(12), a.dp(4), a.dp(12), a.dp(4));
        TypedValue tv = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        r.setBackgroundResource(tv.resourceId);
        TextView t = new TextView(a);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setTextColor(a.color(R.color.on_surface));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(t);
        if (summary != null && !summary.isEmpty()) r.addView(caption(a, summary));
        if (click != null) r.setOnClickListener(click);
        return r;
    }

    /** 카드 안 한 줄짜리 입력칸 */
    static EditText input(MainActivity a, String text, String hint, int max) {
        EditText e = new EditText(a);
        e.setSingleLine(true);
        e.setText(text == null ? "" : text);
        if (text != null && !text.isEmpty()) e.setSelection(text.length());
        e.setSelectAllOnFocus(true);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        if (max > 0) e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        e.setTextColor(a.color(R.color.on_surface));
        e.setHintTextColor(a.color(R.color.on_surface_variant));
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        e.setBackground(round(a, a.color(R.color.surface_variant), 14));
        e.setPadding(a.dp(14), a.dp(12), a.dp(14), a.dp(12));
        return e;
    }

    /**
     * 사이트 확인 카드 — 파비콘/첫 글자 배지 + 이름 + 도메인 + 묻는 말 + [취소] [확인].
     * 말로 추가(VoiceShortcutAdd)·말로 이동(VoiceCommand)이 같은 모양을 쓴다.
     */
    static Dialog confirmSite(final MainActivity a, String name, String url, String ask,
                              String okLabel, final Runnable ok) {
        return confirmSite(a, name, url, ask, okLabel, ok, null, null);
    }

   static Dialog confirmSite(final MainActivity a, String name, String url, String ask, String okLabel, final Runnable ok, String extraLabel, final Runnable extra) { return confirmSite(a, name, url, ask, okLabel, ok, extraLabel, extra, null, null); }
    static Dialog confirmSite(final MainActivity a, String name, String url, String ask,
                              String okLabel, final Runnable ok,
                              String extraLabel, final Runnable extra, String extra2Label, final Runnable extra2) {
        // 둘 다 있으면 한 줄에 둘(2.0.41 말로 추가: 이 사이트 아님 · 웹 검색), 하나만 있으면 넓은 버튼 하나
        if (extraLabel != null && extra != null && extra2Label != null && extra2 != null) {
            return confirmSite(a, name, url, ask, okLabel, ok, null, null, extraLabel, extra, extra2Label, extra2);
        }
        if (extraLabel != null && extra != null) {
            return confirmSite(a, name, url, ask, okLabel, ok, extraLabel, extra, null, null, null, null);
        }
        return confirmSite(a, name, url, ask, okLabel, ok, extra2Label, extra2, null, null, null, null);
    }

    /**
     * 사이트 확인 카드 — [취소] [확인] 아래에 넓은 버튼 하나(wide, 예: ☆ 바로가기 추가 후 이동)와
     * 두 칸 줄 하나(pairLeft · pairRight, 예: 검색 · 다른 사이트 — 2.0.47)를 필요한 것만 붙인다. 누르면 카드를 닫고 실행.
     */
    static Dialog confirmSite(final MainActivity a, String name, String url, String ask,
                              String okLabel, final Runnable ok,
                              String wideLabel, final Runnable wide,
                              String pairLeftLabel, final Runnable pairLeft,
                              String pairRightLabel, final Runnable pairRight) {
        LinearLayout card = card(a, 24);
        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout badge = badge(a, 44, name, url);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(a.dp(44), a.dp(44));
        blp.rightMargin = a.dp(14);
        head.addView(badge, blp);
        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(heading(a, name == null ? "" : name, 17));
        String host = ShortcutFolderStore.Pure.host(url);
        if (!host.isEmpty()) texts.addView(caption(a, host));
        head.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(head);
        TextView q = askText(a, ask);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qlp.topMargin = a.dp(16);
        card.addView(q, qlp);
        final Dialog[] holder = new Dialog[1];
        LinearLayout row = buttons(a, "취소", v -> {
            if (holder[0] != null) holder[0].dismiss();
        }, okLabel, a.accent(), a.onAccent(), v -> {
            if (holder[0] != null) holder[0].dismiss();
            ok.run();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = a.dp(18);
        card.addView(row, rlp);
        if (wideLabel != null && wide != null) {
            TextView ex = button(a, wideLabel, a.color(R.color.accent_soft), a.accent(), v -> {
                if (holder[0] != null) holder[0].dismiss();
                wide.run();
            });
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, a.dp(BUTTON_H));
            elp.topMargin = a.dp(10);
            card.addView(ex, elp);
        }
        if (pairLeftLabel != null && pairLeft != null && pairRightLabel != null && pairRight != null) {
            LinearLayout erow = buttons(a, pairLeftLabel, v -> {
                if (holder[0] != null) holder[0].dismiss();
                pairLeft.run();
            }, pairRightLabel, a.color(R.color.accent_soft), a.accent(), v -> {
                if (holder[0] != null) holder[0].dismiss();
                pairRight.run();
            });
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            elp.topMargin = a.dp(10);
            card.addView(erow, elp);
        }
        Dialog d = cardDialog(a, card);
        holder[0] = d;
        return d;
    }

    /** 저장 버튼이 값을 받는 창의 처리 — false를 돌려주면 창을 닫지 않는다 (잘못된 값 안내) */
    interface OnSave {
        boolean save(String value);
    }

    /** 둥근 카드 확인 창 (지우기 등 — 제목 + 설명 + [취소] [확인]) */
    static Dialog confirm(final MainActivity a, String title, String message, String okLabel,
                         boolean danger, final Runnable ok) {
        LinearLayout card = card(a, 24);
        card.addView(heading(a, title, 17));
        TextView m = askText(a, message);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = a.dp(10);
        card.addView(m, mlp);
        final Dialog[] holder = new Dialog[1];
        LinearLayout row = buttons(a, "취소", v -> {
            if (holder[0] != null) holder[0].dismiss();
        }, okLabel, danger ? a.color(R.color.error) : a.accent(),
                danger ? a.color(R.color.on_accent) : a.onAccent(), v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    ok.run();
                });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = a.dp(18);
        card.addView(row, rlp);
        Dialog d = cardDialog(a, card);
        holder[0] = d;
        return d;
    }

    /** 둥근 카드 입력 창 (이름 고치기·새 폴더) — [취소] [저장] */
    static Dialog inputCard(final MainActivity a, String title, String hint, String text, int max,
                            String okLabel, final OnSave onSave) {
        LinearLayout card = card(a, 24);
        card.addView(heading(a, title, 17));
        final EditText e = input(a, text, hint, max);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = a.dp(14);
        card.addView(e, elp);
        final Dialog[] holder = new Dialog[1];
        LinearLayout row = buttons(a, "취소", v -> {
            if (holder[0] != null) holder[0].dismiss();
        }, okLabel, a.accent(), a.onAccent(), v -> {
            String n = e.getText().toString().trim();
            if (onSave.save(n) && holder[0] != null) holder[0].dismiss();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = a.dp(18);
        card.addView(row, rlp);
        Dialog d = cardDialog(a, card);
        holder[0] = d;
        return d;
    }

    /** 둥근 카드 선택 목록 (⋮ 메뉴 — 이름 고치기·폴더로 옮기기 등). 고르면 닫힌다. */
    static Dialog listCard(final MainActivity a, String title, String[] items,
                           final java.util.function.IntConsumer pick) {
        LinearLayout card = card(a, 24);
        card.addView(heading(a, title, 17));
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            LinearLayout r = cardRow(a, items[i], null, v -> {
                if (holder[0] != null) holder[0].dismiss();
                pick.accept(idx);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = a.dp(2);
            card.addView(r, lp);
        }
        Dialog d = cardDialog(a, card);
        holder[0] = d;
        return d;
    }

}
