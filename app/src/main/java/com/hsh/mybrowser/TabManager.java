package com.hsh.mybrowser;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 단일 WebView 자동 누적 탭 목록(열린 창) — Antigravity.
 *
 * <p>WebView는 기존처럼 딱 1개만 유지해 메모리·배터리·용량 부담을 최소화하면서,
 * 유튜브·인스타그램·네이버 등 방문한 사이트별로 가벼운 축소 사진(240×165 RGB_565 썸네일)과
 * 마지막 주소·제목·스크롤 위치(scrollY)를 최대 15개까지 자동 누적한다.
 * 같은 사이트 안에서는 기존 탭만 갱신하고, 다른 사이트로 가면 이전 사이트가 사진 카드로 남는다.
 */
final class TabManager implements Feature {

    static final String PREF_KEY = "tabs_v1";
    static final float CARD_MAX_DP = 760f;
    private static final int THUMB_W = 240, THUMB_H = 165;
    private static final int THUMB_DELAY_MS = 750;
    /** 복원 예약 뒤 실제 scrollTo 까지의 지연 — 그 사이 탭·주소가 바뀌면 적용하지 않는다 */
    static final int SCROLL_RESTORE_DELAY_MS = 220;
    /** 카드 닫기(✕) 손가락 영역 — 보이는 아이콘은 22dp, 닿는 곳은 이 크기(안드로이드 최소 터치 48dp) */
    static final int CLOSE_HIT_DP = 48;
    static final int CLOSE_ICON_DP = 22;

    final MainActivity a;

    private final List<Pure.Tab> tabs = new ArrayList<>();
    private final LruCache<Integer, Bitmap> thumbs = new LruCache<>(Pure.MAX_TABS);
    private int activeId = 0;
    private int nextId = 1;
    private boolean loaded = false;
    /** 탭 전환 스크롤 복원 요청 — 탭 id·전체 주소가 모두 맞을 때만 적용된다 */
    private final Pure.ScrollRestore scrollRestore = new Pure.ScrollRestore();
    /** 지금 예약된 복원 실행 번호 (0 = 예약 없음) — 늦게 살아난 옛 콜백을 버리는 데 쓴다 */
    private int scrollRunId = 0;
    private TabBadgeView topBtn;
    private Dialog dialog;
    private LinearLayout card;
    private ScrollView scroll;
    private final Runnable thumbTask = this::captureActiveThumb;
    private final Runnable scrollTask = this::applyScrollRestore;

    TabManager(MainActivity a) {
        this.a = a;
    }

    private void captureActiveThumb() {
        if (activeId > 0 && a.web != null && !a.isDestroyed() && !a.isFinishing()
                && !a.video.videoUiActive() && !HomeUrl.isHome(a.currentUrl)) {
            captureThumbFor(activeId);
        }
    }

    // ------------------------------------------------------------------ 스크롤 복원 (탭 전환)

    /** 저장해 둔 위치로 복원을 요청한다 — 예전 예약은 모두 버린다 */
    private void requestScrollRestore(int tabId, String url, int y) {
        scrollRestore.request(tabId, url, y);
        scrollRunId = 0;
        if (a.ui != null) a.ui.removeCallbacks(scrollTask);
    }

    /** 복원 요청·예약을 모두 버린다 (탭 닫기·새 창·홈 — 그 사이 화면이 바뀌면 옛 요청은 죽는다) */
    private void cancelScrollRestore() {
        scrollRestore.cancel();
        scrollRunId = 0;
        if (a.ui != null) a.ui.removeCallbacks(scrollTask);
    }

    /**
     * 예약한 220ms가 지났다 — 그 사이 탭을 바꾸거나 닫았거나 다른 주소로 갔으면 아무것도 하지 않는다.
     * 지금 화면 주소는 WebView 가 실제로 보여 주는 주소(없으면 앱이 아는 주소)로 본다.
     */
    private void applyScrollRestore() {
        if (a.web == null || a.isDestroyed() || a.isFinishing()) return;
        String now = a.web.getUrl();
        if (now == null || now.trim().isEmpty()) now = a.currentUrl;
        int y = scrollRestore.apply(scrollRunId, activeId, now);
        scrollRunId = 0;
        if (y >= 0) a.web.scrollTo(0, y);
    }

    // ------------------------------------------------------------------ 순수 로직 (tests/TabManagerCheck.java)

    static final class Pure {
        private Pure() {
        }

        static final int MAX_TABS = 15;

        /**
         * 탭 전환 스크롤 복원 — 한 번의 요청과, 그 요청으로 예약한 한 번의 실행만 들고 있다.
         *
         * <p>예전에는 `onPageFinished`에서 `Pure.siteKey(url)`만 비교해서, 같은 사이트의 **다른** 주소로
         * 리다이렉트돼도 저장해 둔 위치로 튀었다. 지금은 <b>복원을 요청한 탭 id + 전체 주소(쿼리·프래그먼트 포함)</b>가
         * 모두 같을 때만 복원하고, {@code onPageFinished}에서 예약할 때와 지연 실행 직전에 두 번 확인한다.
         * 겹쳐 온 요청은 단조 증가 번호({@code seq})로 무효가 되므로 A→B→A로 빠르게 돌아와도
         * 첫 번째 A의 늦은 콜백이 살아나지 않고, 탭을 닫으면 {@link #cancel()}로 예약이 사라진다.
         */
        static final class ScrollRestore {
            private int seq;
            private int reqTab, reqY = -1;
            private String reqUrl;
            private int runId, runTab, runY = -1;
            private String runUrl;

            /** 저장된 위치로 복원을 요청한다 (y ≤ 0이면 요청하지 않음 — 맨 위에서 시작) */
            void request(int tabId, String url, int y) {
                seq++;
                clearRun();
                reqTab = 0;
                reqUrl = null;
                reqY = -1;
                String u = url == null ? "" : url.trim();
                if (tabId > 0 && !u.isEmpty() && y > 0) {
                    reqTab = tabId;
                    reqUrl = u;
                    reqY = y;
                }
            }

            boolean pending() {
                return reqY > 0;
            }

            /** 이 탭에 걸린 요청·예약이 있는지 (탭을 닫을 때 그 요청만 버리려고) */
            boolean targets(int tabId) {
                return tabId > 0 && (tabId == reqTab || tabId == runTab);
            }

            /**
             * 페이지 로딩이 끝났다 — 요청한 탭·전체 주소와 같을 때만 지연 실행을 예약한다.
             * 반환: 예약 번호(0 = 예약하지 않음). 그 번호를 그대로 {@link #apply}에 넘긴다.
             */
            int schedule(int pageTabId, String pageUrl) {
                if (!pending()) return 0;
                if (pageTabId != reqTab || !sameUrl(pageUrl, reqUrl)) {
                    cancel();   // 다른 탭이거나 같은 사이트의 다른 주소로 리다이렉트 — 복원하지 않는다
                    return 0;
                }
                seq++;
                runId = seq;
                runTab = reqTab;
                runUrl = reqUrl;
                runY = reqY;
                reqTab = 0;
                reqUrl = null;
                reqY = -1;
                return runId;
            }

            /**
             * 예약한 시각이 됐다 — 예약 번호·지금 탭·지금 주소가 모두 같을 때만 스크롤 위치를 돌려준다.
             * 반환: scrollTo 할 y (적용하지 않으면 -1). 늦게 살아난 옛 번호는 아무것도 건드리지 않는다.
             */
            int apply(int id, int nowTabId, String nowUrl) {
                if (id <= 0 || id != runId) return -1;
                int tab = runTab, y = runY;
                String url = runUrl;
                clearRun();
                return nowTabId == tab && sameUrl(nowUrl, url) ? y : -1;
            }

            /** 요청·예약 모두 버린다 */
            void cancel() {
                seq++;
                clearRun();
                reqTab = 0;
                reqUrl = null;
                reqY = -1;
            }

            private void clearRun() {
                runId = 0;
                runTab = 0;
                runUrl = null;
                runY = -1;
            }
        }

        /** 두 주소가 같은지 — 전체 주소 비교(쿼리·프래그먼트 포함), 앞뒤 공백만 무시한다 */
        static boolean sameUrl(String a, String b) {
            if (a == null || b == null) return false;
            String x = a.trim(), y = b.trim();
            return !x.isEmpty() && x.equals(y);
        }

        static final class Tab {
            final int id;
            String title;
            String url;
            int scrollY;

            Tab(int id, String title, String url, int scrollY) {
                this.id = id;
                this.title = title == null ? "" : title;
                this.url = url == null ? "" : url;
                this.scrollY = Math.max(0, scrollY);
            }
        }

        static String displayTitle(Tab t) {
            if (t == null) return "새 창";
            if (HomeUrl.isHome(t.url) || t.url.isEmpty()) return "홈 화면";
            if (!t.title.trim().isEmpty()) return t.title.trim();
            String h = hostOf(t.url);
            return h.isEmpty() ? t.url : h;
        }

        static String hostOf(String url) {
            if (url == null || url.isEmpty() || HomeUrl.isHome(url)) return "";
            String s = url.trim();
            int at = s.indexOf("://");
            if (at >= 0) s = s.substring(at + 3);
            int slash = s.indexOf('/');
            if (slash >= 0) s = s.substring(0, slash);
            int q = s.indexOf('?');
            if (q >= 0) s = s.substring(0, q);
            int port = s.indexOf(':');
            if (port >= 0) s = s.substring(0, port);
            return s.startsWith("www.") ? s.substring(4) : s;
        }

        /** 사이트 묶음 키 — m.youtube.com · youtu.be → youtube.com, m.search.naver.com → naver.com */
        static String siteKey(String url) {
            String h = hostOf(url).toLowerCase();
            if (h.isEmpty()) return "";
            if (h.equals("youtu.be")) return "youtube.com";
            if (h.equals("twitter.com") || h.endsWith(".twitter.com")) return "x.com";
            String[] p = h.split("\\.");
            if (p.length <= 2) return h;
            String last = p[p.length - 1];
            String prev = p[p.length - 2];
            if (last.length() == 2 && (prev.equals("co") || prev.equals("or") || prev.equals("ne")
                    || prev.equals("go") || prev.equals("ac") || prev.equals("re") || prev.equals("pe")
                    || prev.equals("com") || prev.equals("net") || prev.equals("org"))) {
                return p[p.length - 3] + "." + prev + "." + last;
            }
            return prev + "." + last;
        }

        /** 열린 탭에 자동 누적할 실제 웹페이지인지 (홈·about:blank·로그인 중간 페이지는 제외) */
        static boolean isTrackableUrl(String url) {
            if (url == null || url.isEmpty() || HomeUrl.isHome(url)) return false;
            String low = url.trim().toLowerCase();
            if (!low.startsWith("http://") && !low.startsWith("https://")) return false;
            String h = hostOf(low);
            if (h.isEmpty()) return false;
            return !h.equals("accounts.google.com") && !h.equals("nid.naver.com")
                    && !h.equals("kauth.kakao.com") && !h.equals("accounts.kakao.com");
        }

        static int indexOfId(List<Tab> list, int id) {
            for (int i = 0; i < list.size(); i++) if (list.get(i).id == id) return i;
            return -1;
        }

        static int indexOfSite(List<Tab> list, String key) {
            if (key == null || key.isEmpty()) return -1;
            for (int i = 0; i < list.size(); i++) {
                if (key.equals(siteKey(list.get(i).url))) return i;
            }
            return -1;
        }

        /**
         * 방문한 주소를 사이트별로 자동 누적한다.
         * - 홈이나 추적 제외 주소: 기존 사이트 탭을 덮어쓰지 않고 그대로 보존(반환 0).
         * - 이미 열려 있는 사이트: 그 탭의 주소를 최신으로 갱신하고 맨 앞으로 올린다.
         * - 새 사이트: 새 탭을 맨 앞에 누적하고 MAX_TABS를 넘으면 가장 오래된 탭을 정리한다.
         * 반환값: 활성화된 탭 id (0이면 홈/미변경).
         */
        static int recordVisit(List<Tab> list, String url, int nextId) {
            if (!isTrackableUrl(url)) return 0;
            String key = siteKey(url);
            if (key.isEmpty()) return 0;
            // 혹시 예전 버전에서 저장된 홈 자리표시자 탭이 남아 있으면 정리
            for (int i = list.size() - 1; i >= 0; i--) {
                if (HomeUrl.isHome(list.get(i).url) || list.get(i).url.isEmpty()) list.remove(i);
            }
            int existing = indexOfSite(list, key);
            if (existing >= 0) {
                Tab t = list.remove(existing);
                if (!url.equals(t.url)) {
                    t.url = url;
                    t.scrollY = 0;
                }
                list.add(0, t);
                return t.id;
            }
            Tab created = new Tab(nextId, "", url, 0);
            list.add(0, created);
            trimOldest(list, created.id);
            return created.id;
        }

        /** 새 탭을 맨 앞에 넣고, MAX_TABS를 넘으면 가장 오래된 비활성 탭을 정리한다 */
        static void trimOldest(List<Tab> list, int keepActiveId) {
            while (list.size() > MAX_TABS) {
                int drop = list.size() - 1;
                if (list.get(drop).id == keepActiveId && drop > 0) drop--;
                list.remove(drop);
            }
        }

        /** 탭을 닫은 뒤 다음에 활성화할 탭의 id (남은 탭이 없으면 0) */
        static int nextActiveAfterClose(List<Tab> list, int closedIdx, int activeId, int closedId) {
            if (list.isEmpty()) return 0;
            if (activeId != closedId) return activeId;
            int pick = Math.min(closedIdx, list.size() - 1);
            return list.get(Math.max(0, pick)).id;
        }

        /** 화면 폭(dp)별 그리드 열 수 — 폴드 전면(2열) · 펼친 세로(3열) · 펼친 가로(4열) */
        static int gridCols(int widthDp) {
            if (widthDp >= 820) return 4;
            if (widthDp >= 560) return 3;
            return 2;
        }

        static String summary(int count) {
            if (count <= 0) return "방문한 사이트가 자동 누적돼요";
            return "열린 창 " + count + "개";
        }
    }

    // ------------------------------------------------------------------ 주소창 맨 앞 [N] 겹친 사각형 아이콘

    /** 주소창 맨 앞(애드블록 방패 앞)에 들어가는 겹친 둥근 사각형 [N] 버튼 */
    View buildTopButton() {
        topBtn = new TabBadgeView(a);
        topBtn.setContentDescription("열린 창 목록");
        topBtn.setOnClickListener(v -> show());
        refreshTopBadge();
        return topBtn;
    }

    /** 주소창 포커스 중에는 접어서 입력칸을 넓히고, 평소에는 항상 보인다 */
    void updateTopButton(boolean urlFocused) {
        if (topBtn == null) return;
        topBtn.setVisibility(urlFocused ? View.GONE : View.VISIBLE);
        refreshTopBadge();
    }

    private void refreshTopBadge() {
        if (topBtn == null) return;
        topBtn.setCount(Math.max(1, count()));
        topBtn.setTint(a.color(R.color.on_surface_variant));
    }

    /** 겹친 둥근 사각형 + 안쪽 숫자 아이콘 (100% 벡터 캔버스 드로잉) */
    private static final class TabBadgeView extends View {
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final Path back = new Path();
        private int count = 1;
        private int tint = 0xFF5F6875;

        TabBadgeView(Context c) {
            super(c);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            fill.setStyle(Paint.Style.FILL);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTypeface(Typeface.DEFAULT_BOLD);
        }

        void setCount(int n) {
            if (count == n) return;
            count = n;
            invalidate();
        }

        void setTint(int color) {
            tint = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float d = getResources().getDisplayMetrics().density;
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            float size = 16.5f * d;
            float r = 3.8f * d;
            float off = 2.8f * d;

            float left = cx - size * 0.5f - off * 0.45f;
            float top = cy - size * 0.5f + off * 0.45f;
            box.set(left, top, left + size, top + size);

            stroke.setColor(tint);
            stroke.setStrokeWidth(1.75f * d);
            stroke.setAlpha(180);
            back.reset();
            back.moveTo(left + 3.2f * d, top - off);
            back.lineTo(left + size + off - r, top - off);
            back.quadTo(left + size + off, top - off, left + size + off, top - off + r);
            back.lineTo(left + size + off, top + size - 3.2f * d);
            canvas.drawPath(back, stroke);

            fill.setColor(tint);
            fill.setAlpha(30);
            canvas.drawRoundRect(box, r, r, fill);
            stroke.setAlpha(255);
            canvas.drawRoundRect(box, r, r, stroke);

            String label = count > 99 ? "∞" : String.valueOf(count);
            text.setColor(tint);
            text.setTextSize((count >= 10 ? 9.5f : 11f) * d);
            Paint.FontMetrics fm = text.getFontMetrics();
            float ty = box.centerY() - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(label, box.centerX(), ty, text);
        }
    }

    // ------------------------------------------------------------------ 상태 관리 · 경량 사진 캡처

    private void ensureLoaded() {
        if (loaded || a.prefs == null) return;
        loaded = true;
        String raw = a.prefs.getString(PREF_KEY, "");
        if (!raw.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length() && tabs.size() < Pure.MAX_TABS; i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String u = o.optString("u", "");
                    if (!Pure.isTrackableUrl(u)) continue;
                    if (Pure.indexOfSite(tabs, Pure.siteKey(u)) >= 0) continue;
                    int id = nextId++;
                    tabs.add(new Pure.Tab(id, o.optString("t", ""), u, o.optInt("y", 0)));
                    if (o.optBoolean("a", false)) activeId = id;
                }
            } catch (Exception ignored) {
            }
        }
        if (Pure.isTrackableUrl(a.currentUrl)) {
            int curId = Pure.recordVisit(tabs, a.currentUrl, nextId);
            if (curId == nextId) nextId++;
            activeId = curId;
        } else if (Pure.indexOfId(tabs, activeId) < 0) {
            activeId = 0;
        }
    }

    private void persist() {
        if (a.prefs == null) return;
        JSONArray arr = new JSONArray();
        for (Pure.Tab t : tabs) {
            try {
                JSONObject o = new JSONObject();
                o.put("t", t.title);
                o.put("u", t.url);
                o.put("y", t.scrollY);
                if (t.id == activeId) o.put("a", true);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        a.prefs.edit().putString(PREF_KEY, arr.toString()).apply();
        refreshTopBadge();
    }

    private Pure.Tab findTab(int id) {
        if (id <= 0) return null;
        ensureLoaded();
        int idx = Pure.indexOfId(tabs, id);
        return idx >= 0 ? tabs.get(idx) : null;
    }

    private void captureThumbFor(int tabId) {
        if (tabId <= 0 || a.web == null || a.web.getWidth() <= 0 || a.web.getHeight() <= 0) return;
        try {
            Bitmap bmp = Bitmap.createBitmap(THUMB_W, THUMB_H, Bitmap.Config.RGB_565);
            Canvas cv = new Canvas(bmp);
            float sx = THUMB_W / (float) a.web.getWidth();
            cv.scale(sx, sx);
            cv.translate(-a.web.getScrollX(), -a.web.getScrollY());
            a.web.draw(cv);
            thumbs.put(tabId, bmp);
        } catch (Throwable ignored) {
        }
    }

    private void syncActiveState(boolean captureThumbnail) {
        if (a.web == null || activeId <= 0) return;
        Pure.Tab cur = findTab(activeId);
        if (cur == null) return;
        cur.scrollY = Math.max(0, a.web.getScrollY());
        String title = a.web.getTitle();
        if (title != null && !title.trim().isEmpty() && !HomeUrl.isHome(cur.url)) {
            cur.title = title.trim();
        }
        if (captureThumbnail && !HomeUrl.isHome(a.currentUrl)) {
            captureThumbFor(cur.id);
        }
    }

    int count() {
        ensureLoaded();
        return tabs.size();
    }

    String menuSummary() {
        return Pure.summary(count());
    }

    // ------------------------------------------------------------------ 창 전환 · 생성 · 닫기

    void newTab() {
        ensureLoaded();
        syncActiveState(true);
        activeId = 0;
        persist();
        hide();
        cancelScrollRestore();
        a.bars.goHome();
    }

    void switchTo(int id) {
        ensureLoaded();
        int idx = Pure.indexOfId(tabs, id);
        if (idx < 0) return;
        if (id == activeId && !HomeUrl.isHome(a.currentUrl)) {
            hide();
            return;
        }
        syncActiveState(true);
        Pure.Tab target = tabs.remove(idx);
        tabs.add(0, target);
        activeId = target.id;
        persist();
        hide();
        requestScrollRestore(target.id, target.url, target.scrollY);
        a.web.loadUrl(target.url);
    }

    void closeTab(int id) {
        ensureLoaded();
        int idx = Pure.indexOfId(tabs, id);
        if (idx < 0) return;
        tabs.remove(idx);
        thumbs.remove(id);
        int next = Pure.nextActiveAfterClose(tabs, idx, activeId, id);
        boolean wasActive = (activeId == id);
        activeId = next;
        persist();
        if (next == 0) {
            cancelScrollRestore();
            if (wasActive) {
                hide();
                a.bars.goHome();
            } else if (isOpen()) {
                render();
            }
            return;
        }
        if (wasActive) {
            Pure.Tab t = findTab(next);
            if (t != null) {
                requestScrollRestore(t.id, t.url, t.scrollY);
                a.web.loadUrl(t.url);
            } else {
                cancelScrollRestore();
            }
        } else if (scrollRestore.targets(id)) {
            // 닫힌 탭이 복원을 기다리던 탭이면 그 예약을 버린다 (다른 탭의 복원은 그대로)
            cancelScrollRestore();
        }
        if (isOpen()) render();
    }

    void closeAll() {
        ensureLoaded();
        tabs.clear();
        thumbs.evictAll();
        activeId = 0;
        persist();
        hide();
        cancelScrollRestore();
        a.bars.goHome();
        a.toast("열린 창을 모두 정리했어요");
    }

    // ------------------------------------------------------------------ 썸네일 그리드 카드 UI

    boolean isOpen() {
        return dialog != null && dialog.isShowing();
    }

    void hide() {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        dialog = null;
        card = null;
        scroll = null;
    }

    void show() {
        ensureLoaded();
        syncActiveState(true);
        persist();
        hide();

        card = SheetUi.card(a, 18);
        card.setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(14));
        dialog = SheetUi.cardDialog(a, card, CARD_MAX_DP);
        dialog.setOnDismissListener(d -> {
            dialog = null;
            card = null;
            scroll = null;
        });
        render();
        dialog.show();
    }

    private void render() {
        if (card == null) return;
        card.removeAllViews();

        // 상단 헤더: 열려 있는 탭 (N) + 모두 닫기 + 닫기(✕)
        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleWrap = new LinearLayout(a);
        titleWrap.setOrientation(LinearLayout.VERTICAL);
        TextView title = SheetUi.heading(a, "열려 있는 탭 (" + tabs.size() + ")", 16);
        TextView sub = SheetUi.caption(a, "방문한 사이트가 사진으로 자동 보관돼요");
        titleWrap.addView(title);
        titleWrap.addView(sub);
        head.addView(titleWrap, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!tabs.isEmpty()) {
            TextView clear = pillBtn("모두 닫기", a.color(R.color.surface_variant),
                    a.color(R.color.on_surface_variant), v -> closeAll());
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, a.dp(32));
            clp.rightMargin = a.dp(6);
            head.addView(clear, clp);
        }

        ImageView close = a.iconButton(R.drawable.ic_close, a.color(R.color.on_surface_variant), v -> hide());
        head.addView(close, new LinearLayout.LayoutParams(a.dp(34), a.dp(34)));

        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = a.dp(12);
        card.addView(head, hlp);

        int widthDp = Math.round(a.getResources().getDisplayMetrics().widthPixels
                / a.getResources().getDisplayMetrics().density);
        int cols = Pure.gridCols(widthDp);
        int gap = a.dp(10);

        LinearLayout grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);

        int totalItems = tabs.size() + 1; // 방문 탭들 + 마지막 '+' 새 창 타일
        for (int i = 0; i < totalItems; i += cols) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = a.dp(12);

            for (int c = 0; c < cols; c++) {
                int idx = i + c;
                View cell;
                if (idx < tabs.size()) {
                    cell = buildTabCard(tabs.get(idx), cols);
                } else if (idx == tabs.size()) {
                    cell = buildNewTabCard(cols);
                } else {
                    cell = new View(a);
                }
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c > 0) clp.leftMargin = gap;
                row.addView(cell, clp);
            }
            grid.addView(row, rlp);
        }

        scroll = SheetUi.scroll(a, grid);
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        SheetUi.capCard(a, card, scroll);
    }

    private View buildTabCard(final Pure.Tab t, int cols) {
        boolean isActive = t.id == activeId && !HomeUrl.isHome(a.currentUrl);
        int previewH = a.dp(cols >= 4 ? 92 : (cols == 3 ? 104 : 112));
        int corner = a.dp(12);

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setOnClickListener(v -> switchTo(t.id));

        FrameLayout frame = new FrameLayout(a);
        GradientDrawable border = new GradientDrawable();
        border.setCornerRadius(corner);
        border.setColor(a.color(R.color.surface_container));
        border.setStroke(isActive ? a.dp(2.5f) : a.dp(1),
                isActive ? a.accent() : a.color(R.color.outline));
        frame.setBackground(border);
        frame.setClipToOutline(true);
        int pad = isActive ? a.dp(2) : a.dp(1);
        frame.setPadding(pad, pad, pad, pad);

        Bitmap bmp = thumbs.get(t.id);
        if (bmp != null && !bmp.isRecycled()) {
            ImageView iv = new ImageView(a);
            iv.setImageBitmap(bmp);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            frame.addView(iv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            LinearLayout fallback = new LinearLayout(a);
            fallback.setOrientation(LinearLayout.VERTICAL);
            fallback.setGravity(Gravity.CENTER);
            fallback.setBackgroundColor(a.color(R.color.surface_variant));
            String label = shortSiteName(t);
            fallback.addView(SheetUi.badge(a, 40, label, t.url),
                    new LinearLayout.LayoutParams(a.dp(40), a.dp(40)));
            frame.addView(fallback, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        // 우상단 닫기(✕) — 보이는 아이콘은 22×22dp 그대로, 손가락이 닿는 영역은 48×48dp
        // (22dp 원은 48dp 판 안 우상단에 5dp 여백으로 두어 예전과 같은 자리에 그려진다)
        FrameLayout xHit = new FrameLayout(a);
        xHit.setContentDescription("탭 닫기");
        xHit.setOnClickListener(v -> closeTab(t.id));
        frame.addView(xHit, new FrameLayout.LayoutParams(
                a.dp(CLOSE_HIT_DP), a.dp(CLOSE_HIT_DP), Gravity.TOP | Gravity.END));

        TextView xBtn = new TextView(a);
        xBtn.setText("✕");
        xBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        xBtn.setTextColor(0xFFFFFFFF);
        xBtn.setGravity(Gravity.CENTER);
        xBtn.setClickable(false);
        xBtn.setFocusable(false);
        xBtn.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        GradientDrawable xBg = new GradientDrawable();
        xBg.setShape(GradientDrawable.OVAL);
        xBg.setColor(0xAA101318);
        xBtn.setBackground(xBg);
        FrameLayout.LayoutParams xlp = new FrameLayout.LayoutParams(
                a.dp(CLOSE_ICON_DP), a.dp(CLOSE_ICON_DP), Gravity.TOP | Gravity.END);
        xlp.topMargin = a.dp(5);
        xlp.rightMargin = a.dp(5);
        xHit.addView(xBtn, xlp);

        col.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, previewH));

        // 카드 아래: 파비콘 + 사이트 이름
        LinearLayout meta = new LinearLayout(a);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        meta.setGravity(Gravity.CENTER);
        meta.setPadding(a.dp(2), a.dp(6), a.dp(2), 0);

        String titleText = shortSiteName(t);
        meta.addView(SheetUi.badge(a, 18, titleText, t.url),
                new LinearLayout.LayoutParams(a.dp(18), a.dp(18)));

        TextView name = new TextView(a);
        name.setText(titleText);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        name.setTypeface(isActive ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        name.setTextColor(isActive ? a.accent() : a.color(R.color.on_surface));
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.leftMargin = a.dp(5);
        meta.addView(name, nlp);

        col.addView(meta, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return col;
    }

    private View buildNewTabCard(int cols) {
        int previewH = a.dp(cols >= 4 ? 92 : (cols == 3 ? 104 : 112));

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setOnClickListener(v -> newTab());

        FrameLayout frame = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(a.dp(12));
        bg.setColor(a.color(R.color.surface_variant));
        bg.setStroke(a.dp(1), a.color(R.color.outline));
        frame.setBackground(bg);

        TextView plus = new TextView(a);
        plus.setText("+");
        plus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        plus.setTextColor(a.color(R.color.on_surface_variant));
        plus.setGravity(Gravity.CENTER);
        frame.addView(plus, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        col.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, previewH));

        TextView label = new TextView(a);
        label.setText("홈 · 새 창");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        label.setTextColor(a.color(R.color.on_surface_variant));
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, a.dp(6), 0, 0);
        col.addView(label);
        return col;
    }

    private static String shortSiteName(Pure.Tab t) {
        String key = Pure.siteKey(t.url);
        if (key.equals("youtube.com")) return "YouTube";
        if (key.equals("instagram.com")) return "Instagram";
        if (key.equals("naver.com")) return "NAVER";
        if (key.equals("daum.net")) return "Daum";
        if (key.equals("google.com") || key.equals("google.co.kr")) return "Google";
        if (key.equals("x.com")) return "X";
        String title = Pure.displayTitle(t);
        return title.length() > 16 ? title.substring(0, 16) + "…" : title;
    }

    private TextView pillBtn(String label, int bgColor, int textColor, View.OnClickListener click) {
        TextView tv = new TextView(a);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(textColor);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(a.dp(10), 0, a.dp(10), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(a.dp(12));
        bg.setColor(bgColor);
        tv.setBackground(bg);
        tv.setOnClickListener(click);
        return tv;
    }

    // ------------------------------------------------------------------ Feature 알림

    @Override
    public void onUrlChanged(String url) {
        if (url == null || url.isEmpty()) return;
        ensureLoaded();
        a.ui.removeCallbacks(thumbTask);
        // 다른 사이트나 홈으로 벗어나기 직전, 기존 탭 사진이 없으면 확보
        if (activeId > 0) {
            Pure.Tab prev = findTab(activeId);
            String newKey = Pure.siteKey(url);
            if (prev != null && (!Pure.isTrackableUrl(url) || !newKey.equals(Pure.siteKey(prev.url)))) {
                syncActiveState(thumbs.get(prev.id) == null);
            }
        }
        int nextActive = Pure.recordVisit(tabs, url, nextId);
        if (nextActive == nextId) nextId++;
        if (nextActive == 0) {
            if (HomeUrl.isHome(url)) activeId = 0;
        } else {
            activeId = nextActive;
        }
        persist();
    }

    @Override
    public void onPageFinished(String url) {
        if (url == null || url.isEmpty()) return;
        ensureLoaded();
        if (!Pure.isTrackableUrl(url)) {
            if (HomeUrl.isHome(url)) {
                activeId = 0;
                cancelScrollRestore();   // 홈으로 온 뒤 옛 탭 위치로 튀지 않게
                refreshTopBadge();
            }
            return;
        }
        int id = Pure.recordVisit(tabs, url, nextId);
        if (id == nextId) nextId++;
        activeId = id;
        Pure.Tab cur = findTab(activeId);
        if (cur != null && a.web != null && a.web.getTitle() != null && !a.web.getTitle().trim().isEmpty()) {
            cur.title = a.web.getTitle().trim();
        }
        // 같은 탭·같은 전체 주소일 때만 220ms 뒤 복원을 예약한다 (사이트만 같고 주소가 다르면 복원 안 함)
        int runId = scrollRestore.schedule(activeId, url);
        if (runId > 0) {
            scrollRunId = runId;
            a.ui.removeCallbacks(scrollTask);
            a.ui.postDelayed(scrollTask, SCROLL_RESTORE_DELAY_MS);
        }
        persist();
        // 페이지가 그려진 직후 가벼운 썸네일 사진 1장 자동 캡처
        a.ui.removeCallbacks(thumbTask);
        a.ui.postDelayed(thumbTask, THUMB_DELAY_MS);
    }

    @Override
    public void onThemeChanged() {
        refreshTopBadge();
    }

    @Override
    public void onPause() {
        a.ui.removeCallbacks(thumbTask);
        if (loaded) {
            syncActiveState(true);
            persist();
        }
    }

    @Override
    public void onScreenChanged() {
        if (isOpen()) {
            SheetUi.relayout(dialog, a, CARD_MAX_DP);
            render();
        }
    }

    @Override
    public boolean onBack() {
        if (!isOpen()) return false;
        hide();
        return true;
    }

    @Override
    public void onDestroy() {
        a.ui.removeCallbacks(thumbTask);
        a.ui.removeCallbacks(scrollTask);
        hide();
        thumbs.evictAll();
    }
}
