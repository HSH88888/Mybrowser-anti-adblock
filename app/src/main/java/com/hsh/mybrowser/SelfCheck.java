package com.hsh.mybrowser;

import android.app.Dialog;
import android.os.Build;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 앱 안 자가 점검 (1.0.127 · Antigravity 8항목 고도화) — 더보기 › 앱 설정 맨 아래 `자가 점검`.
 *
 * <p>누르면 폰에서 <b>지금 바로</b> 여덟 가지를 확인하고, 항목별 `✓ 통과 / ✕ 실패`와
 * 총 `N/8 통과`를 둥근 카드({@link SheetUi#cardDialog}) 하나에 보여 준다.
 * <ol>
 *   <li><b>홈 바로가기 · Bridge</b> — 저장된 바로가기(JSON) 읽기 · {@link ShortcutFolderStore} 직렬화
 *       · {@link HomeRestore} 규칙 · {@link Bridge#getDials()} 응답.</li>
 *   <li><b>핵심 JS 자산 · 웹뷰 실행</b> — `assets/js` 핵심 스크립트 5개 존재·로딩({@link Js}) + 웹뷰 실행 응답.</li>
 *   <li><b>테마 · 웹 다크 모드 연동</b> — {@link Prefs} 테마·웹 다크·연동 읽기 + 임시 토글 즉시 원복.</li>
 *   <li><b>전체화면 ⛶ 제어 · 복구</b> — {@link FullscreenBar#Pure}·{@link VideoControls#Pure} 규칙 + 층 참조.</li>
 *   <li><b>JS 가드 충돌 점검</b> — `assets/js` 전체 중복 실행 방지 가드 겹침 0건 + 현재 페이지 함수 검증.</li>
 *   <li><b>화면 레이아웃 맞춤</b> — 실제 `widthDp × heightDp`·화면 구분 + 상단 줄({@link TopBarFit})·카드 폭({@link SheetUi#cardWidth}).</li>
 *   <li><b>열린 탭 · 확장 허브 · 축소</b> — {@link TabManager#Pure}(자동 누적·LRU·15개 제한) · {@link ExtensionHub#Pure}(격리 규칙) · 축소 허용 설정.</li>
 *   <li><b>현재 페이지 실시간 진단</b> — 지금 열려 있는 페이지의 viewport 반복 충돌(프리징 징후)·touch-action 핀치 차단·가로 넘침·영상 상태 점검.</li>
 * </ol>
 *
 * <p>하단에 `결과 복사` · `닫기` 버튼을 나란히 두어, 문제 발견 시 진단 리포트를 그대로 복사해 공유할 수 있다.
 * 기능 파일이지만 {@code Feature}는 아니다 — `MainActivity`는 <b>0줄</b>.
 * {@link Pure}는 안드로이드 클래스를 쓰지 않는 순수 판단 — `tests/SelfCheckCheck.java`가 확인한다.
 */
final class SelfCheck {
    private SelfCheck() {
    }

    // ------------------------------------------------------------------ 창

    /**
     * 점검하고 결과 카드를 띄운다. 카드는 먼저 뜨고(항목은 `확인하는 중…`), 웹뷰 확인만 응답을 기다렸다가 채운다.
     * @return 띄운 카드 창 (부른 쪽이 {@code MenuDialogs.track}으로 기억해 둔다)
     */
    static Dialog show(final MainActivity a) {
        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, "자가 점검", 17));
        final TextView sum = SheetUi.caption(a, Pure.summary(0, 0, Pure.ITEM_COUNT));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = a.dp(4);
        card.addView(sum, slp);

        // 항목 줄은 카드 안 스크롤에 담는다 — 폴드 전면을 가로로 돌린 짧은 화면에서도 버튼이 화면 안에 남는다
        LinearLayout list = SheetUi.body(a);
        final TextView[] rows = new TextView[Pure.ITEM_COUNT];
        for (int i = 0; i < Pure.ITEM_COUNT; i++) {
            TextView t = new TextView(a);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            t.setLineSpacing(a.dp(2), 1f);
            rows[i] = t;
            pending(a, t, Pure.NAMES[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = a.dp(i == 0 ? 10 : 8);
            list.addView(t, lp);
        }
        final ScrollView listScroll = SheetUi.scroll(a, list);
        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp2.topMargin = a.dp(2);
        card.addView(listScroll, slp2);

        final Pure.Item[] items = new Pure.Item[Pure.ITEM_COUNT];
        final Dialog[] holder = new Dialog[1];

        // 하단 버튼 2칸: [결과 복사] [닫기] — 기존 SheetUi.BUTTON_H(48dp) 통일
        LinearLayout btnRow = new LinearLayout(a);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView copyBtn = SheetUi.button(a, "결과 복사", a.color(R.color.surface_variant),
                a.color(R.color.on_surface), v -> {
                    DisplayMetrics dm = a.getResources().getDisplayMetrics();
                    int wDp = dm.density > 0 ? Math.round(dm.widthPixels / dm.density) : 0;
                    int hDp = dm.density > 0 ? Math.round(dm.heightPixels / dm.density) : 0;
                    String screen = Pure.screenKind(wDp, hDp) + " " + wDp + "×" + hDp + "dp";
                    String host = HomeUrl.isHome(a.currentUrl) ? "홈 화면" : TabManager.Pure.hostOf(a.currentUrl);
                    a.copy(Pure.formatReport(items, screen, host));
                });
        TextView close = SheetUi.button(a, "닫기", a.accent(), a.onAccent(), v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, a.dp(SheetUi.BUTTON_H), 1f);
        b1.rightMargin = a.dp(8);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, a.dp(SheetUi.BUTTON_H), 1f);
        btnRow.addView(copyBtn, b1);
        btnRow.addView(close, b2);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = a.dp(16);
        card.addView(btnRow, clp);

        Dialog d = SheetUi.cardDialog(a, card);
        holder[0] = d;
        d.setOnShowListener(x -> SheetUi.capCard(a, card, listScroll));
        d.show();

        // ---- 폰 안에서 바로 되는 점검 5가지 (웹뷰 확인 3가지는 응답을 기다린다)
        put(a, rows, sum, items, 0, home(a));
        put(a, rows, sum, items, 2, theme(a));
        put(a, rows, sum, items, 3, fullscreen(a));
        put(a, rows, sum, items, 5, layout(a));
        put(a, rows, sum, items, 6, tabsAndExtensions(a));
        Pure.Item asset = core(a);
        if (!asset.ok) put(a, rows, sum, items, 1, asset);
        Pure.Item guard = guards(a);
        if (!guard.ok) put(a, rows, sum, items, 4, guard);
        recap(a, card, listScroll);

        if (a.web == null) {
            if (items[1] == null) {
                put(a, rows, sum, items, 1, new Pure.Item(Pure.NAMES[1], false, "웹 화면 참조 없음"));
            }
            if (items[4] == null) {
                put(a, rows, sum, items, 4, new Pure.Item(Pure.NAMES[4], false, "웹 화면 참조 없음"));
            }
            if (items[7] == null) {
                put(a, rows, sum, items, 7, new Pure.Item(Pure.NAMES[7], false, "웹 화면 참조 없음"));
            }
            return d;
        }

        // 응답이 없으면 2.5초 뒤 실패로 마무리 (이미 채운 항목은 건드리지 않는다)
        a.ui.postDelayed(() -> {
            if (!d.isShowing()) return;
            String why = "웹뷰 응답 없음 (" + (Pure.PROBE_TIMEOUT_MS / 1000.0) + "초)";
            if (items[1] == null) put(a, rows, sum, items, 1, new Pure.Item(Pure.NAMES[1], false, why));
            if (items[4] == null) put(a, rows, sum, items, 4, new Pure.Item(Pure.NAMES[4], false, why));
            if (items[7] == null) put(a, rows, sum, items, 7, new Pure.Item(Pure.NAMES[7], false, why));
            recap(a, card, listScroll);
        }, Pure.PROBE_TIMEOUT_MS);

        a.web.evaluateJavascript(Pure.PROBE_JS, raw -> {
            boolean alive = Pure.probeAlive(raw);
            if (items[1] == null) {
                put(a, rows, sum, items, 1, asset.ok && alive
                        ? new Pure.Item(Pure.NAMES[1], true,
                                "핵심 스크립트 " + Pure.CORE_JS.length + "개 · 웹뷰 실행 정상")
                        : new Pure.Item(Pure.NAMES[1], false, "웹뷰 응답 없음"));
            }
            if (items[4] == null) {
                String report = alive ? Pure.probeGuard(raw) : "";
                if (!alive) {
                    put(a, rows, sum, items, 4, new Pure.Item(Pure.NAMES[4], false, "웹뷰 응답 없음"));
                } else if (!Pure.pageGuardOk(report)) {
                    put(a, rows, sum, items, 4, new Pure.Item(Pure.NAMES[4], false, Pure.guardPageDetail(report)));
                } else {
                    put(a, rows, sum, items, 4, new Pure.Item(Pure.NAMES[4], true,
                            guard.detail + " · " + Pure.guardPageDetail(report)));
                }
            }
            recap(a, card, listScroll);
        });

        // ---- ⑧ 현재 페이지 실시간 진단 (250ms 동안 viewport 반복 충돌 감시 + 핀치 차단·가로 넘침·영상 점검)
        final boolean isHomeNow = MainActivity.isHome(a.currentUrl);
        if (isHomeNow) {
            put(a, rows, sum, items, 7, new Pure.Item(Pure.NAMES[7], true, "홈 화면 · 충돌·넘침 없음"));
            recap(a, card, listScroll);
        } else {
            a.web.evaluateJavascript(Pure.LOOP_WATCH_JS, null);
            a.ui.postDelayed(() -> {
                if (!d.isShowing() || a.web == null || items[7] != null) return;
                a.web.evaluateJavascript(Pure.PAGE_DIAG_JS, raw -> {
                    if (items[7] != null) return;
                    boolean expectZoom = Prefs.forceZoom(a.prefs) && !LinkRouter.isYouTube(a.currentUrl);
                    put(a, rows, sum, items, 7, Pure.interpretPageDiag(raw, expectZoom));
                    recap(a, card, listScroll);
                });
            }, Pure.LOOP_WATCH_MS);
        }
        return d;
    }

    /** 결과 글자가 길어졌으니 목록 높이를 다시 잡는다 (넘치면 카드 안에서 스크롤, 버튼은 늘 화면 안) */
    private static void recap(MainActivity a, LinearLayout card, ScrollView scroll) {
        card.post(() -> SheetUi.capCard(a, card, scroll));
    }

    /** 항목 하나를 채우고 요약(N/N 통과)을 다시 센다 */
    private static void put(MainActivity a, TextView[] rows, TextView sum,
                            Pure.Item[] items, int i, Pure.Item item) {
        items[i] = item;
        paint(a, rows[i], item);
        sum.setText(Pure.summary(Pure.passed(items), Pure.settled(items), Pure.ITEM_COUNT));
    }

    /** ✓ / ✕ + 항목 이름 + 결과 (표시만) */
    private static void paint(MainActivity a, TextView v, Pure.Item item) {
        String mark = Pure.mark(item.ok) + " ";
        String text = mark + item.name + " — " + (item.ok ? item.detail : item.why());
        SpannableString s = new SpannableString(text);
        s.setSpan(new ForegroundColorSpan(item.ok ? a.accent() : a.color(R.color.error)),
                0, mark.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        v.setTextColor(a.color(R.color.on_surface));
        v.setText(s);
    }

    private static void pending(MainActivity a, TextView v, String name) {
        v.setTextColor(a.color(R.color.on_surface_variant));
        v.setText("· " + name + " — 확인하는 중…");
    }

    // ------------------------------------------------------------------ ① 홈 바로가기 · Bridge

    private static Pure.Item home(MainActivity a) {
        String name = Pure.NAMES[0];
        String raw = a.prefs.getString(Prefs.DIALS, MainActivity.DEFAULT_DIALS);
        int stored;
        try {
            stored = new JSONArray(raw).length();
        } catch (Exception e) {
            return new Pure.Item(name, false, "저장된 바로가기(JSON)를 읽지 못함");
        }
        List<ShortcutFolderStore.Pure.Item> all = a.shortcuts.store.all();
        int again;
        try {
            again = new JSONArray(ShortcutFolderStore.Pure.write(all)).length();
        } catch (Exception e) {
            return new Pure.Item(name, false, "바로가기를 다시 글로 쓰지 못함");
        }
        if (again != all.size()) {
            return new Pure.Item(name, false, "직렬화 뒤 개수가 다름 (" + all.size() + " → " + again + ")");
        }
        if (!Pure.homeRestoreRules()) return new Pure.Item(name, false, "홈 복원 규칙(HomeRestore) 이상");
        boolean isHome = MainActivity.isHome(a.currentUrl);
        String bridge = new Bridge(a).getDials();
        String expect = isHome ? raw : "[]";
        if (bridge == null || !bridge.equals(expect)) {
            return new Pure.Item(name, false,
                    isHome ? "Bridge.getDials가 저장값과 다름" : "홈이 아닌데 Bridge가 빈 목록을 주지 않음");
        }
        return new Pure.Item(name, true, "바로가기 " + stored + "개 · Bridge "
                + (isHome ? "홈 응답 정상" : "다른 페이지 → 빈 목록"));
    }

    // ------------------------------------------------------------------ ② 핵심 JS 자산 (웹뷰 실행은 응답 뒤)

    private static Pure.Item core(MainActivity a) {
        String name = Pure.NAMES[1];
        String missing = Pure.missing(Pure.CORE_JS, assetJs(a));
        if (!missing.isEmpty()) return new Pure.Item(name, false, missing + " 없음");
        String empty = Pure.emptyLoaded(Pure.CORE_JS, loaded());
        if (!empty.isEmpty()) return new Pure.Item(name, false, "앱이 읽지 못한 스크립트 — " + empty);
        return new Pure.Item(name, true, "핵심 스크립트 " + Pure.CORE_JS.length + "개 · 앱이 읽어 둠");
    }

    /** {@link Pure#CORE_JS}와 **같은 순서**로 {@link Js}가 읽어 둔 글자 */
    private static String[] loaded() {
        return new String[]{Js.WEB_DARK, Js.VIDEO_QUALITY,
                Js.YT_UNMUTE, Js.TRANSLATE, Js.VIDEO_SPEED};
    }

    // ------------------------------------------------------------------ ③ 테마 · 웹 다크 모드

    private static Pure.Item theme(MainActivity a) {
        String name = Pure.NAMES[2];
        int saved = a.prefs.getInt(Prefs.UI_THEME, MainActivity.UI_FOLLOW);
        // 2.0.72: 유효한 값 = 고른 적 없음 또는 테마 목록(UiTheme) 안의 번호 (누아르 = 2도 정상)
        if (saved != MainActivity.UI_FOLLOW && !UiTheme.valid(saved)) {
            return new Pure.Item(name, false, "앱 테마 저장값이 범위 밖 (" + saved + ")");
        }
        boolean on = Prefs.webDark(a.prefs);
        boolean linked = Prefs.themeLinkWebDark(a.prefs);
        a.prefs.edit().putBoolean(Prefs.WEB_DARK, !on).commit();
        boolean flipped = Prefs.webDark(a.prefs);
        a.prefs.edit().putBoolean(Prefs.WEB_DARK, on).commit();
        boolean back = Prefs.webDark(a.prefs);
        if (!Pure.toggleRestored(on, flipped, back)) {
            a.prefs.edit().putBoolean(Prefs.WEB_DARK, on).commit();
            return new Pure.Item(name, false, "웹 다크 설정을 되돌리지 못함");
        }
        boolean newWebView = Build.VERSION.SDK_INT >= WebDarkMode.ALGORITHMIC_SDK;
        return new Pure.Item(name, true, "웹 다크 " + Pure.webDarkMode(on, a.isNight(), newWebView)
                + " · 연동 " + (linked ? "켬" : "꺼짐"));
    }

    // ------------------------------------------------------------------ ④ 전체화면 ⛶

    private static Pure.Item fullscreen(MainActivity a) {
        String name = Pure.NAMES[3];
        String bad = Pure.fullscreenRules();
        if (!bad.isEmpty()) return new Pure.Item(name, false, bad);
        if (a.web == null) return new Pure.Item(name, false, "웹 화면 참조 없음");
        if (a.overlay == null) return new Pure.Item(name, false, "영상 조절 층 참조 없음");
        if (a.topBar == null || a.bottomBar == null) return new Pure.Item(name, false, "상·하단 막대 참조 없음");
        boolean attached = a.overlay.getParent() != null
                && (a.rootView == null || a.overlay.getParent() == a.rootView);
        if (!attached) return new Pure.Item(name, false, "영상 조절 층이 화면에 붙어 있지 않음");
        return new Pure.Item(name, true, "⛶·전체화면 판별 정상 · 영상 층 연결됨");
    }

    // ------------------------------------------------------------------ ⑤ JS 가드 (현재 페이지는 응답 뒤)

    private static Pure.Item guards(MainActivity a) {
        String name = Pure.NAMES[4];
        Map<String, String> src = new LinkedHashMap<>();
        for (String f : assetJs(a)) {
            if (f == null || !f.endsWith(".js")) continue;
            src.put(f, readAsset(a, "js/" + f));
        }
        if (src.isEmpty()) return new Pure.Item(name, false, "assets/js를 읽지 못함");
        List<String> dup = Pure.duplicateGuards(src);
        if (!dup.isEmpty()) return new Pure.Item(name, false, "가드 이름이 겹침 — " + Pure.join(dup));
        return new Pure.Item(name, true, "가드 이름 겹침 없음 (" + src.size() + "개 파일)");
    }

    // ------------------------------------------------------------------ ⑥ 화면 레이아웃 맞춤

    private static Pure.Item layout(MainActivity a) {
        String name = Pure.NAMES[5];
        DisplayMetrics m = a.getResources().getDisplayMetrics();
        int w = m.density > 0 ? Math.round(m.widthPixels / m.density) : 0;
        int h = m.density > 0 ? Math.round(m.heightPixels / m.density) : 0;
        if (w <= 0) return new Pure.Item(name, false, "화면 폭을 재지 못함");
        String kind = Pure.screenKind(w, h);
        if (!Pure.topBarFits(w)) {
            return new Pure.Item(name, false, kind + " " + w + "dp — 상단 [N]·🌙·⇊·⛶가 잘림");
        }
        if (!Pure.sheetFits(w)) {
            return new Pure.Item(name, false, kind + " " + w + "dp — 카드 창이 화면 밖으로 나감");
        }
        if (!Pure.narrowestFits()) {
            return new Pure.Item(name, false, "가장 좁은 344dp(전면)에서 상단·카드가 잘림");
        }
        int want = a.dp(Pure.sheetWidthDp(w));
        int card = SheetUi.cardWidth(a);
        if (Math.abs(card - want) > a.dp(2)) {
            return new Pure.Item(name, false, "카드 폭이 계산과 다름 (" + Math.round(card / m.density)
                    + "dp ≠ " + Pure.sheetWidthDp(w) + "dp)");
        }
        return new Pure.Item(name, true, kind + " " + w + "×" + h + "dp · 카드 "
                + Pure.sheetWidthDp(w) + "dp · 최소 344dp 여유");
    }

    // ------------------------------------------------------------------ ⑦ 열린 탭 · 확장 허브 · 축소

    private static Pure.Item tabsAndExtensions(MainActivity a) {
        String name = Pure.NAMES[6];
        String bad = Pure.antigravityRules();
        if (!bad.isEmpty()) return new Pure.Item(name, false, bad);
        if (Js.EXT_YT_LR == null || Js.EXT_YT_LR.trim().isEmpty()) {
            return new Pure.Item(name, false, "유튜브 확장 스크립트(ext_yt_lr.js) 미로드");
        }
        int tabCount = a.tabs != null ? a.tabs.count() : 0;
        String extSummary = a.extensions != null ? a.extensions.menuSummary() : "꺼짐";
        return new Pure.Item(name, true,
                "열린 탭 " + tabCount + "/" + TabManager.Pure.MAX_TABS
                        + " · 확장 " + extSummary);
    }

    // ------------------------------------------------------------------ 자산 읽기

    /** `assets/js`의 파일 이름들 (못 읽으면 빈 배열) */
    private static String[] assetJs(MainActivity a) {
        try {
            String[] names = a.getAssets().list("js");
            return names == null ? new String[0] : names;
        } catch (IOException e) {
            return new String[0];
        }
    }

    /** assets 안 글자 파일 하나 (없거나 못 읽으면 빈 문자열) */
    private static String readAsset(MainActivity a, String path) {
        try (InputStream in = a.getAssets().open(path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    // ------------------------------------------------------------------ 순수 판단 (안드로이드 없이 돎)

    static final class Pure {
        private Pure() {
        }

        /**
         * 핵심 스크립트 5개 — 화면의 핵심 기능이 전부 이 파일들에서 온다.
         * ※ {@link SelfCheck#loaded()}와 **같은 순서**여야 한다.
         */
        static final String[] CORE_JS = {
                "web_dark.js", "video_quality.js",
                "yt_unmute.js", "translate_pick.js", "video_speed.js"
        };

        /** 점검 항목 이름 (카드에 이 순서로 나온다) */
        static final String[] NAMES = {
                "홈 바로가기 · Bridge",
                "핵심 JS 자산 · 웹뷰 실행",
                "테마 · 웹 다크 모드 연동",
                "전체화면 ⛶ 제어 · 복구",
                "JS 가드 충돌 점검",
                "화면 레이아웃 맞춤",
                "열린 탭 · 확장 허브",
                "현재 페이지 실시간 진단"
        };

        /** 항목 수 — 카드 요약의 분모 */
        static final int ITEM_COUNT = NAMES.length;

        /** 웹뷰가 이만큼(ms) 안에 답하지 않으면 실패로 본다 */
        static final int PROBE_TIMEOUT_MS = 2500;
        /** 현재 페이지 viewport 반복 충돌(무한루프 징후) 감시 시간(ms) */
        static final int LOOP_WATCH_MS = 280;
        /** 280ms 안에 viewport가 이 횟수 이상 연속 변경되면 충돌 경고 */
        static final int LOOP_WARN_COUNT = 6;
        /** 가로 넘침 경고 기준 (px) */
        static final int OVERFLOW_WARN_PX = 24;

        /** 웹뷰 점검 스크립트가 돌려주는 첫 표식 (`myb` + 1+1) */
        static final String ALIVE = "myb2";
        static final String DIAG_TAG = "diag1";

        /**
         * 웹뷰가 살아 있는지 + 지금 페이지의 가드가 제 함수를 남겼는지 한 번에 보는 스크립트.
         * 돌려주는 글자: {@code "myb2|설치 수|깨진 가드,|__myb 키 수"}.
         */
        static final String PROBE_JS =
                "(function(){var p=[['__mybVqi','__mybQuality'],"
                        + "['__mybWebDark','__mybWebDark'],['__mybYtUnmute','__mybYtUnmute'],"
                        + "['__mybTr','__mybTr'],['__mybSpeed','__mybSpeed']];"
                        + "var bad=[],set=0,i,g;"
                        + "for(i=0;i<p.length;i++){g=window[p[i][0]];"
                        + "if(g===undefined||g===null||g===0)continue;set++;"
                        + "if(typeof window[p[i][1]]!=='function')bad.push(p[i][0]);}"
                        + "var n=0,k;for(k in window){if(k.indexOf('__myb')===0)n++;}"
                        + "return '" + ALIVE + "|'+set+'|'+bad.join(',')+'|'+n;})()";

        /** 250ms 동안 meta[name=viewport] 변이 횟수를 세어 무한루프 징후를 조기 탐지 */
        static final String LOOP_WATCH_JS =
                "(function(){window.__mybDiagMut=0;"
                        + "try{var obs=new MutationObserver(function(){window.__mybDiagMut++;});"
                        + "obs.observe(document.documentElement,{subtree:true,attributes:true,attributeFilter:['content']});"
                        + "setTimeout(function(){obs.disconnect();},250);}catch(e){}})()";

        /**
         * 현재 페이지 실시간 진단 스크립트.
         * 반환: {@code "diag1|viewport변이수|확대잠금(0/1)|터치액션상태|가로넘침px|영상수"}
         */
        static final String PAGE_DIAG_JS =
                "(function(){try{"
                        + "var mut=window.__mybDiagMut||0;"
                        + "var m=document.querySelector('meta[name=viewport]');"
                        + "var c=m?(m.getAttribute('content')||''):'';"
                        + "var locked=(/user-scalable\\s*=\\s*(no|0)\\b/i.test(c))?1:0;"
                        + "var cx=Math.floor((window.innerWidth||0)/2),cy=Math.floor((window.innerHeight||0)/2);"
                        + "var el=document.elementFromPoint?document.elementFromPoint(cx,cy):document.body;"
                        + "var ta=el&&window.getComputedStyle?getComputedStyle(el).touchAction:'auto';"
                        + "var blockedTa=(ta&&ta!=='auto'&&ta.indexOf('pinch-zoom')<0)?ta:'ok';"
                        + "var ov=Math.max(0,Math.round((document.documentElement.scrollWidth||0)-(window.innerWidth||0)));"
                        + "var vc=document.querySelectorAll('video').length;"
                        + "return '" + DIAG_TAG + "|'+mut+'|'+locked+'|'+blockedTa+'|'+ov+'|'+vc;"
                        + "}catch(e){return '" + DIAG_TAG + "|err';}})()";

        /** 중복 실행 방지 가드 한 줄: `if (window.__mybX) return;` */
        private static final Pattern GUARD = Pattern.compile(
                "if\\s*\\(\\s*window\\.(__myb\\w*).*?\\)\\s*\\{?\\s*return\\b");

        /** 점검 항목 하나의 결과 */
        static final class Item {
            final String name;
            final boolean ok;
            final String detail;

            Item(String name, boolean ok, String detail) {
                this.name = name == null ? "" : name;
                this.ok = ok;
                this.detail = detail == null ? "" : detail;
            }

            String why() {
                return detail.trim().isEmpty() ? "확인 실패" : detail.trim();
            }

            String text() {
                return mark(ok) + " " + name + " — " + (ok ? detail : why());
            }
        }

        static String mark(boolean ok) {
            return ok ? "✓" : "✕";
        }

        static int passed(Item[] items) {
            int n = 0;
            if (items != null) for (Item i : items) if (i != null && i.ok) n++;
            return n;
        }

        static int settled(Item[] items) {
            int n = 0;
            if (items != null) for (Item i : items) if (i != null) n++;
            return n;
        }

        static String summary(int pass, int settled, int total) {
            if (total <= 0) return "점검 항목 없음";
            if (settled < total) return "확인하는 중… " + pass + "/" + total + " 통과";
            if (pass >= total) return total + "/" + total + " 통과";
            return pass + "/" + total + " 통과 — " + (total - pass) + "가지 실패";
        }

        static String missing(String[] core, String[] present) {
            List<String> out = new ArrayList<>();
            if (core != null) {
                for (String c : core) {
                    boolean there = false;
                    if (present != null) {
                        for (String p : present) {
                            if (c.equals(p)) {
                                there = true;
                                break;
                            }
                        }
                    }
                    if (!there) out.add(c);
                }
            }
            return join(out);
        }

        static String emptyLoaded(String[] core, String[] loaded) {
            List<String> out = new ArrayList<>();
            if (core == null || loaded == null) return "";
            for (int i = 0; i < core.length && i < loaded.length; i++) {
                String s = loaded[i];
                if (s == null || s.trim().isEmpty()) out.add(core[i]);
            }
            return join(out);
        }

        static List<String> guardNames(String src) {
            List<String> out = new ArrayList<>();
            if (src == null) return out;
            for (String line : src.split("\n")) {
                String t = line.trim();
                if (t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")) continue;
                Matcher m = GUARD.matcher(t);
                while (m.find()) {
                    String n = m.group(1);
                    if (!out.contains(n)) out.add(n);
                }
            }
            return out;
        }

        static List<String> duplicateGuards(Map<String, String> byFile) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            if (byFile != null) {
                for (String src : byFile.values()) {
                    for (String n : guardNames(src)) {
                        Integer c = counts.get(n);
                        counts.put(n, c == null ? 1 : c + 1);
                    }
                }
            }
            List<String> dup = new ArrayList<>();
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                if (e.getValue() != null && e.getValue() > 1) dup.add(e.getKey());
            }
            return dup;
        }

        static String field(String report, int i) {
            if (report == null) return "";
            String[] p = report.split("\\|", -1);
            return i >= 0 && i < p.length ? p[i].trim() : "";
        }

        static boolean pageGuardOk(String report) {
            String r = report == null ? "" : report.trim();
            if (r.isEmpty()) return false;
            return field(r, 1).isEmpty();
        }

        static String guardPageDetail(String report) {
            String r = report == null ? "" : report.trim();
            if (r.isEmpty()) return "페이지 응답 없음";
            String bad = field(r, 1);
            if (!bad.isEmpty()) return "가드 충돌 — " + bad.replace(",", ", ");
            String set = field(r, 0);
            return "이 페이지 스크립트 " + (set.isEmpty() ? "0" : set) + "개";
        }

        static String stripped(String raw) {
            if (raw == null) return "";
            String s = raw.trim();
            if (s.isEmpty() || "null".equals(s) || "undefined".equals(s)) return "";
            if (s.length() >= 2 && s.charAt(0) == '"' && s.charAt(s.length() - 1) == '"') {
                s = s.substring(1, s.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
            }
            return s;
        }

        static boolean probeAlive(String raw) {
            return stripped(raw).startsWith(ALIVE + "|");
        }

        static String probeGuard(String raw) {
            String s = stripped(raw);
            int i = s.indexOf('|');
            return i < 0 ? "" : s.substring(i + 1);
        }

        static boolean toggleRestored(boolean original, boolean flipped, boolean restored) {
            return flipped != original && restored == original;
        }

        static String webDarkMode(boolean on, boolean night, boolean newWebView) {
            if (!on) return "꺼짐";
            return WebDarkMode.Pure.nativeDark(on, night, newWebView) ? "알고리즘 다크" : "CSS 필터";
        }

        /** 현재 페이지 실시간 진단 응답 해석 (`diag1|mut|locked|ta|overflow|videos`) */
        static Item interpretPageDiag(String raw, boolean expectZoomUnlocked) {
            String name = NAMES[7];
            String s = stripped(raw);
            if (!s.startsWith(DIAG_TAG + "|") || s.equals(DIAG_TAG + "|err")) {
                return new Item(name, false, "페이지 상태 응답 없음");
            }
            int mut = parseIntSafe(field(s, 1));
            boolean locked = "1".equals(field(s, 2));
            String ta = field(s, 3);
            int ov = parseIntSafe(field(s, 4));
            int videos = parseIntSafe(field(s, 5));

            if (mut >= LOOP_WARN_COUNT) {
                return new Item(name, false, "viewport 반복 충돌 감지 (" + mut + "회/250ms)");
            }
            if (expectZoomUnlocked && locked) {
                return new Item(name, false, "확대 잠금(user-scalable=no) 미해제");
            }
            List<String> notes = new ArrayList<>();
            notes.add("충돌 없음");
            if (ta.isEmpty() || "ok".equals(ta)) notes.add("핀치 허용");
            else notes.add("핀치 주의(" + ta + ")");
            notes.add(ov > OVERFLOW_WARN_PX ? "가로 넘침 +" + ov + "px" : "넘침 없음");
            if (videos > 0) notes.add("영상 " + videos + "개");
            return new Item(name, true, joinDot(notes));
        }

        private static int parseIntSafe(String v) {
            try {
                return Integer.parseInt(v);
            } catch (Exception e) {
                return 0;
            }
        }

        private static String joinDot(List<String> list) {
            StringBuilder sb = new StringBuilder();
            for (String s : list) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(s);
            }
            return sb.toString();
        }

        /** Antigravity 신규 핵심 기능(자동 누적 탭 · 독립 확장 허브) 순수 규칙 회귀 감시 */
        static String antigravityRules() {
            if (TabManager.Pure.MAX_TABS != 15) return "열린 탭 상한이 15개가 아님";
            if (!"youtube.com".equals(TabManager.Pure.siteKey("https://m.youtube.com/watch?v=1"))) {
                return "유튜브 사이트 묶기 이상";
            }
            List<TabManager.Pure.Tab> sim = new ArrayList<>();
            TabManager.Pure.recordVisit(sim, "https://m.youtube.com/watch?v=1", 1);
            TabManager.Pure.recordVisit(sim, HomeUrl.HOME, 2);
            TabManager.Pure.recordVisit(sim, "https://www.instagram.com/reels/1", 2);
            if (sim.size() != 2) return "방문 사이트 자동 누적 이상 (" + sim.size() + ")";
            if (TabManager.Pure.gridCols(344) != 2 || TabManager.Pure.gridCols(750) != 3
                    || TabManager.Pure.gridCols(860) != 4) {
                return "열린 탭 그리드 열 계산 이상";
            }
            if (ExtensionHub.Pure.ALL.length < 1 || ExtensionHub.Pure.ALL[0].defaultOn) {
                return "확장 기본 꺼짐(격리) 규칙 위반";
            }
            if (!ExtensionHub.Pure.matchesUrl(ExtensionHub.Pure.EXT_YT_LR, "https://m.youtube.com/watch?v=1")
                    || ExtensionHub.Pure.matchesUrl(ExtensionHub.Pure.EXT_YT_LR, "https://www.instagram.com/")) {
                return "확장 주소 매칭 규칙 이상";
            }
            return "";
        }

        /** 진단 결과를 클립보드 복사·공유용 텍스트 리포트로 정리 */
        static String formatReport(Item[] items, String screenInfo, String hostInfo) {
            StringBuilder sb = new StringBuilder();
            sb.append("[마이브라우저 안티 자가 점검] ")
                    .append(summary(passed(items), settled(items), ITEM_COUNT)).append('\n');
            if (screenInfo != null && !screenInfo.isEmpty()) {
                sb.append("화면: ").append(screenInfo);
                if (hostInfo != null && !hostInfo.isEmpty()) sb.append(" · 페이지: ").append(hostInfo);
                sb.append('\n');
            }
            if (items != null) {
                for (int i = 0; i < items.length; i++) {
                    if (items[i] != null) sb.append(items[i].text()).append('\n');
                    else sb.append("· ").append(i < NAMES.length ? NAMES[i] : "").append(" — 확인 중\n");
                }
            }
            return sb.toString().trim();
        }

        static String fullscreenRules() {
            if (!FullscreenBar.Pure.active(true, false, false)) return "⛶ 전체 페이지에서 막대가 움직이지 않음";
            if (FullscreenBar.Pure.active(true, true, false)) return "진짜 전체화면에서 막대가 함께 움직임";
            if (FullscreenBar.Pure.active(false, false, false)) return "일반 화면에서 막대가 움직임";
            // 2.0.25 덮기(오버레이) — 모드 판단과 숨김 거리 (일반 화면은 상태바 띠 밑으로만 올라간다)
            if (FullscreenBar.Pure.mode(false, false, false, false, true, true) != FullscreenBar.Pure.MODE_NORMAL)
                return "일반 화면이 덮기 모드가 아님";
            if (FullscreenBar.Pure.mode(true, false, false, false, true, true) != FullscreenBar.Pure.MODE_IMMERSIVE)
                return "⛶가 전체 페이지 모드가 아님";
            if (FullscreenBar.Pure.mode(false, false, false, true, true, true) != FullscreenBar.Pure.MODE_NONE)
                return "홈에서 막대가 떠 있음";
            if (FullscreenBar.Pure.mode(false, false, false, false, false, true) != FullscreenBar.Pure.MODE_NONE)
                return "설정을 껐는데 막대가 떠 있음";
            // 2.0.26 — ⛶ 자동 숨김 설정을 끄면 ⛶에서도 막대가 자리를 차지한다(고정)
            if (FullscreenBar.Pure.mode(true, false, false, false, true, false) != FullscreenBar.Pure.MODE_NONE)
                return "전체화면 바 숨김을 껐는데 ⛶에서 막대가 떠 있음";
            if (FullscreenBar.Pure.bottomVisiblePx(104, 1000) != 0)
                return "하단 막대가 숨었는데 확장 카드용 높이가 0이 아님";
            if (FullscreenBar.Pure.bottomHiddenY(0) < 1) return "막대 숨김 거리 계산 이상";
            if (FullscreenBar.Pure.topHiddenY(104, 32) != -72) return "상단 막대가 상태바 밑으로만 올라가지 않음";
            if (FullscreenBar.Pure.slideY(1000, -72) != -72 || FullscreenBar.Pure.slideY(0, -72) != 0)
                return "막대 이동 거리 계산 이상";
            if (!FullscreenBar.Pure.twoFingers(2) || FullscreenBar.Pure.twoFingers(1)) return "두 손가락 판별 이상";
            if (!VideoControls.Pure.showExit(false, true)) return "⛶에서 나가기 ✕가 숨음";
            if (!VideoControls.Pure.showExit(true, false)) return "진짜 전체화면에서 나가기 ✕가 숨음";
            if (VideoControls.Pure.showExit(false, false)) return "일반 화면에 나가기 ✕가 보임";
            if (!VideoControls.Pure.inMiddleBand(500, 1000)) return "제어창 가로 가운데 터치가 막힘";
            if (VideoControls.Pure.inMiddleBand(100, 1000)) return "유튜브 로고 자리가 제어창 터치 범위에 들어감";
            if (!VideoControls.Pure.touchShowsControls(true, true, 500, 10, 1000, 160)) return "위쪽 터치로 제어창이 안 뜸";
            if (VideoControls.Pure.touchShowsControls(true, true, 500, 900, 1000, 160)) return "아래쪽 터치에도 제어창이 뜸";
            if (VideoControls.Pure.ENTRY_ASPECT != 0) return "전체화면 진입이 저장한 비율로 시작함";
            return "";
        }

        static final int WIDE_DP = 600;
        static final int CARD_MAX_DP = 380, CARD_GAP_DP = 32, CARD_WRAP_DP = 20;
        static final int NARROW_DP = TopBarFit.NARROW_SCREEN_DP;

        static String screenKind(int widthDp, int heightDp) {
            if (widthDp <= 0 || heightDp <= 0) return "알 수 없음";
            if (Math.min(widthDp, heightDp) < WIDE_DP) {
                return widthDp > heightDp ? "전면 가로" : "전면(좁은 화면)";
            }
            return widthDp > heightDp ? "펼친 가로" : "펼친 세로";
        }

        static int sheetWidthDp(int screenDp) {
            if (screenDp <= 0) return 0;
            return Math.min(screenDp - CARD_GAP_DP, CARD_MAX_DP);
        }

        static boolean sheetFits(int screenDp) {
            return screenDp > 0 && sheetWidthDp(screenDp) > 0 && sheetWidthDp(screenDp) + CARD_WRAP_DP <= screenDp;
        }

        static boolean topBarFits(int screenDp) {
            return TopBarFit.fits(screenDp, true);
        }

        static boolean narrowestFits() {
            return topBarFits(NARROW_DP) && sheetFits(NARROW_DP);
        }

        static boolean homeRestoreRules() {
            return HomeRestore.REDRAW_JS != null && HomeRestore.REDRAW_JS.contains("refreshDials")
                    && "u".equals(HomeRestore.adopt(" u ", ""))
                    && "now".equals(HomeRestore.adopt(null, "now"))
                    && "now".equals(HomeRestore.adopt("   ", "now"));
        }

        static String join(List<String> list) {
            if (list == null || list.isEmpty()) return "";
            StringBuilder out = new StringBuilder();
            for (String s : list) {
                if (out.length() > 0) out.append(", ");
                out.append(s);
            }
            return out.toString();
        }
    }
}
