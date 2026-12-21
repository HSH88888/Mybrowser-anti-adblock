package com.hsh.mybrowser;

import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * 하단 '더보기'(⋮) — **화면 우측 하단에 뜨는 크롬식 팝업 카드** 와 메뉴 번호 표(M_*·ID_*).
 *
 * <p>1.0.101: 목록을 **카드 하나 안에서 전환(드릴다운)**한다. 예전에는 `도구 설정`·`영상`·`페이지 설정`·
 * `앱 설정`을 누르면 아래에서 넓은 박스 시트가 따로 올라왔는데, 이제는 같은 카드에서 머리만
 * `← 도구`(뒤로 가기) + `✕`로 바뀌고 목록이 바뀐다 — 팝업이 닫히지 않고, 토글도 그 자리에서 켜고 끈다.
 * <pre>
 *   [파비콘] 페이지 제목            [공유]
 *            google.com
 *   ───────────────────────────
 *   ⛶  주소창 숨김 (전체화면)
 *   · · · · · · · · · · · · · ·   ← 점선 구획
 *   🛠  도구 (번역 켬)          ›   ← 누르면 같은 카드가 '도구' 목록으로
 *   🎬  영상                     ›
 *   ⚙  페이지 설정               ›
 *   · · · · · · · · · · · · · ·
 *   🛡  광고 차단 [켬]
 *   ▶  백그라운드 재생 [켬]
 *   · · · · · · · · · · · · · ·
 *   ⚙  앱 설정 (네이버 · 화이트)  ›
 *   내 브라우저 1.0.N
 * </pre>
 * 카드 높이·자리는 {@link MenuLayout} — 하단 7칸과 시스템 내비게이션 바 위로 8dp, 상태바 아래로 8dp를
 * 넘지 않는다(폴드 펼친 가로·세로·전면 커버 모두). 목록은 좁은 폴드 커버 화면에서도 잘리지 않게
 * ScrollView에 담고, 넘치면 목록만 줄인다.
 *
 * <p>하위 목록의 내용은 {@link MenuDialogs#pageBody(int)}가 만들고(역할 분담: 카드 틀 = 이 파일,
 * 목록 내용·창·항목 처리 = MenuDialogs), 고르기 창·안내 창은 그쪽의 둥근 카드다.
 * 번호(M_*·ID_*)와 항목 동작은 1.0.100 그대로 — 항목을 고칠 때는 {@link MenuDialogs#handle(int)}.
 * 이 클래스는 Feature 하나로 남아 있다(알림으로 팝업·창을 함께 닫고, 뒤로 가기는 하위 목록에서 첫 화면으로).
 */
final class BrowserMenu implements Feature {
    final MainActivity a;
    /** 고르기 카드·안내 카드·항목 처리 (1.0.97에서 이 파일에서 갈라져 나옴) */
    final MenuDialogs dialogs;
    /** 바둑판 모양 그리기 (2.0.55) — 겉모습만, 동작은 dialogs 그대로 */
    private final MenuGrid grid;
    /** 업데이트 확인 (2.0.85) — 버전 줄 [업데이트 확인] → update-list 조회·다운로드 */
    final UpdateChecker update;

    BrowserMenu(MainActivity a) {
        this.a = a;
        this.dialogs = new MenuDialogs(this);
        this.grid = new MenuGrid(this);
        this.update = new UpdateChecker(a);
    }

    static final int M_ADD_HOME = 1, M_SHARE = 3, M_COPY = 4,
            M_ADBLOCK = 10, M_DESKTOP = 12, M_BGPLAY = 13, M_IMMERSIVE = 14, M_READ_SET = 15, M_READ = 16, M_TEXT = 17, M_SHORTS = 18, M_YTQ = 19, M_ENGINE = 20, M_ZOOM = 21,
            M_THEME = 30, M_CLEAR = 40,
            // 묶음(하위 목록)과 영상 화질 개선 — 1.0.101부터 이 번호들은 카드 안 전환(드릴다운)이다
            M_VIDEO = 24, M_PAGE = 25, M_APP = 26, M_FX = 27,
            M_YT_RESUME = 28, M_AVSYNC = 29, M_IG_FIT = 31,
            // 도구 목록(1.0.88의 '도구 설정'이 1.0.101에서 '도구' 목록으로 넓어짐)
            M_TOOL_SET = 32, M_TR_LANG = 33, M_ASK_TAIL = 34, M_SCROLL_SPEED = 35, M_WEB_DARK = 36,
            // 앱 설정 맨 아래 '자가 점검' (1.0.127 — 누르면 둥근 카드에 항목별 통과/실패를 보여 준다)
            M_SELF_CHECK = 37,
            // 앱 설정 '스크롤하면 위·아래 바 숨기기' 스위치 (2.0.22 — 2.0.26부터 기본 꺼짐, FullscreenBar가 읽는다)
            M_BAR_HIDE = 38,
            // 앱 설정 '전체화면에서 위·아래 바 숨기기' 스위치 (2.0.26 — 기본 켜짐, 바로 위 스위치 옆)
            M_IMM_BAR_HIDE = 39,
            // 🎬 영상 › 재생 '첫 영상 한 번 새로고침' · '광고 감지 알림' (2.0.48 — 둘 다 기본 켜짐)
            M_YT_FIRST_RELOAD = 41, M_YT_AD_NOTICE = 42,
            // 앱 설정 '더보기 바둑판 모양' 스위치 (2.0.55 — 기본 켜짐, 끄면 예전 목록 모양)
            M_MENU_GRID = 43,
            // 페이지 설정 '인스타 돋보기 1:1 칸' 스위치 (2.0.56 — 기본 켜짐, 사진은 자르지 않고 줄여 넣음)
            M_IG_EXPLORE = 44,
            // 영상 '화질 필터' 고르는 창 (2.0.61)
            M_VIDEO_FILTER = 45,
            // 인스타그램 구역 '영상 전체 보이기' (2.0.66)
            M_IG_FULL = 46,
            // 영상 '부하 표시' (2.0.74 — 영상 재생 중 CPU·RAM, 기본 꺼짐) · '음장 효과' 창 (2.0.75)
            M_LOAD_METER = 47, M_SOUND_FX = 48,
            // 영상 › 재생 '광고 새로고침 횟수 제한' (2.0.80 — 기본 꺼짐 = 무제한, 켜면 영상당 5번)
            M_YT_AD_LIMIT = 49,
            // 묶음 안의 '▸ 제목' 머리줄 (누를 수 없음 — 이제 목록의 그룹 머리줄이 대신함)
            H_YTQ = 50, H_ENGINE = 51, H_SPEED = 53,
            // 앱 설정 맨 아래 '버전 1.0.N' (누를 수 없음, 어떤 APK가 깔렸는지 확인용)
            H_VERSION = 54,
            // 1.0.2 — 더보기 첫 화면 '광고 데이터 추출' (광고 차단 줄 바로 아래 · 광고가 뜨면 눌러 최근 요청·DOM을 보내는 버튼)
            M_ADBLOCK_EXPORT = 55;
    // 테마 고르기: ID_THEME + 테마 번호(UiTheme — 200 화이트 · 201 다크 · 202 누아르 …, 2.0.72에서 목록으로)
    // 210부터는 비워 둔다(테마 10개까지). 예전 이름 ID_THEME_LIGHT·DARK는 별칭으로 남김
    static final int ID_THEME = 200, ID_THEME_LIGHT = ID_THEME + UiTheme.LIGHT, ID_THEME_DARK = ID_THEME + UiTheme.DARK;

    /** 테마 메뉴 번호인지 → 테마 번호 (아니면 -1) */
    static int themeOf(int id) {
        int t = id - ID_THEME;
        return UiTheme.valid(t) ? t : -1;
    }
    static final int G_ENGINE = 1, G_TEXT = 3, G_YTQ = 4, G_TEXT_ALL = 5, G_SPEED = 6;
    // 재생 속도 메뉴 번호: 500+i (PlaybackSpeed.Pure.PCTS 순서)
    static final int ID_SPEED = 500;
    // 글자 크기 고르기 (120 = 인스타그램 처음 값). 지금 값이 목록에 없으면(예전에 고른 125 등) 목록에 끼워 넣음
    static final int[] TEXT_ZOOMS = {80, 90, 100, 110, 120, 130, 150};
    // 글자 크기 메뉴 번호: 이 사이트만 300+i, 모든 사이트 기본 320+i, 이 사이트 설정 지우기 340, 칸 제목 341·342
    static final int ID_TZ_SITE = 300, ID_TZ_ALL = 320, ID_TZ_CLEAR = 340, ID_TZ_HDR1 = 341, ID_TZ_HDR2 = 342;

    // 카드 안에서 전환하는 목록 (1.0.101 — 팝업은 그대로 두고 내용만 바뀐다)
    static final int PAGE_MAIN = 0, PAGE_TOOLS = 1, PAGE_VIDEO = 2, PAGE_PAGE = 3, PAGE_APP = 4;

    /** 이 번호를 누르면 카드 안에서 목록이 바뀐다 (팝업을 닫지 않는다). 그 밖은 PAGE_MAIN */
    static int pageOf(int id) {
        switch (id) {
            case M_TOOL_SET: return PAGE_TOOLS;
            case M_VIDEO: return PAGE_VIDEO;
            case M_PAGE: return PAGE_PAGE;
            case M_APP: return PAGE_APP;
            default: return PAGE_MAIN;
        }
    }

    private PopupWindow pop;      // 더보기 팝업 카드 (1.0.88)
    private LinearLayout popCard; // 창에 붙은 카드 — 페이지가 바뀌면 **내용만** 갈아 끼운다
    private int page = PAGE_MAIN;

    // ------------------------------------------------------------------ 더보기 팝업

    boolean isOpen() {
        return (pop != null && pop.isShowing()) || dialogs.isOpen() || update.isShowing();
    }

    void hide() {
        if (pop != null && pop.isShowing()) pop.dismiss();
        pop = null;
        popCard = null;
        page = PAGE_MAIN;
        dialogs.close();
        update.close();
    }

    /** 지금 카드에 보이는 목록 (PAGE_*) */
    int page() {
        return page;
    }

    /** 하단 ⋮ 버튼이 부르는 곳 — 열려 있으면 닫고, 아니면 버튼 위에 카드를 띄운다 */
    void showMenu(View anchor) {
        if (isOpen()) {
            hide();
            return;
        }
        hide();
        page = PAGE_MAIN;
        showPopup();
    }

    /**
     * 우측 하단(더보기 버튼 위)에 뜨는 둥근 카드.
     * 창 높이는 **한 번만** 화면에 들어가는 만큼(`popupMaxHeight`)으로 잡고, 카드는 창 아래에 붙인다 —
     * 그래서 목록을 바꿔도 창 위치·크기가 흔들리지 않고 카드만 위아래로 늘었다 줄었다 한다.
     * 카드 바깥(투명한 위쪽)을 누르면 닫힌다.
     */
    private void showPopup() {
        popCard = new LinearLayout(a);
        popCard.setOrientation(LinearLayout.VERTICAL);
        popCard.setBackground(cardBackground());
        popCard.setClipToOutline(true);   // 둥근 모서리 밖으로 목록이 나가지 않게
        popCard.setClickable(true);       // 카드 안을 누른 것이 바깥(닫기)까지 내려가지 않게
        render();

        FrameLayout holder = new FrameLayout(a);
        holder.addView(popCard, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        holder.setClickable(true);
        holder.setOnClickListener(v -> hide());   // 카드 바깥을 누르면 닫기 (PopupWindow 바깥과 같은 동작)

        pop = new PopupWindow(holder, popupWidth(), popupMaxHeight());
        pop.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pop.setOutsideTouchable(true);   // 바깥을 누르면 닫기
        pop.setFocusable(true);
        pop.setElevation(a.dp(12));
        pop.showAtLocation(a.bottomBar != null ? a.bottomBar : a.rootView,
                Gravity.BOTTOM | Gravity.END, popupSideMargin(), popupBottomOffset());
    }

    /** 카드 안에서 다른 목록으로 전환 (1.0.101 — 팝업은 그대로, 닫지 않는다) */
    void showPage(int p) {
        if (pop == null || !pop.isShowing()) return;
        page = p;
        render();
    }

    /** 하위 목록에서 첫 화면으로 (← 머리·뒤로 가기). 이미 첫 화면이면 false */
    boolean backToMain() {
        if (page == PAGE_MAIN) return false;
        page = PAGE_MAIN;
        render();
        return true;
    }

    /** 지금 페이지의 머리·목록을 다시 그리고, 목록 높이를 화면에 맞춘다 */
    private void render() {
        if (popCard == null) return;
        popCard.removeAllViews();
        boolean home = MainActivity.isHome(a.currentUrl);
        View head = page == PAGE_MAIN ? header(home) : drillHeader();
        View line = solidLine();
        // 2.0.55: 바둑판 모양이면 첫 화면을 칸으로 (하위 목록은 목록 모양에서만 들어온다)
        LinearLayout body = page != PAGE_MAIN ? dialogs.pageBody(page)
                : gridOn() ? grid.build(home, MenuLayout.gridColumns(screenWidthDp())) : buildMain();
        ScrollView sc = SheetUi.scroll(a, body);
        View ver = versionLine();
        if (page != PAGE_MAIN) ver.setVisibility(View.GONE);   // 버전 줄은 첫 화면에만
        popCard.addView(head);
        popCard.addView(line);
        popCard.addView(sc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        popCard.addView(ver);

        int w = popupWidth();
        int maxH = popupMaxHeight();
        // ① 목록을 다 편 높이를 재고 ② 넘치면 목록(ScrollView)만 줄여 다시 잰다
        popCard.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int full = popCard.getMeasuredHeight();
        if (full > maxH) {
            setHeight(sc, MenuLayout.bodyHeight(maxH, full - sc.getMeasuredHeight()));
            popCard.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST));
        }
    }

    private static void setHeight(View v, int h) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp == null || lp.height == h) return;
        lp.height = h;
        v.setLayoutParams(lp);
    }

    /** 카드 바탕 — 둥근 모서리 + 얇은 테두리 (화이트·다크 모두 바탕과 구분되게) */
    private Drawable cardBackground() {
        // 2.0.72 누아르: 가죽결 + 은색 테두리 한 줄 (SheetUi.card와 같은 모양)
        if (a.noir()) return Leather.card(a, 4);
        GradientDrawable g = new GradientDrawable();
        g.setColor(a.color(R.color.surface));
        g.setCornerRadius(a.dp(20));
        g.setStroke(Math.max(1, a.dp(0.6f)), a.color(R.color.outline));
        return g;
    }

    /** 카드 폭 — 좁은 폴드 커버 화면에서도 양옆 여백이 남게 */
    private int popupWidth() {
        int screen = a.getResources().getDisplayMetrics().widthPixels;
        if (a.rootView != null && a.rootView.getWidth() > 0) screen = a.rootView.getWidth();
        // 2.0.55: 바둑판 모양은 펼친 화면에서 카드를 넓힌다 (전면 화면은 목록과 같은 폭)
        if (gridOn()) return a.dp(MenuLayout.gridCardWidthDp(screenWidthDp()));
        return Math.min(a.dp(320), Math.max(a.dp(220), screen - a.dp(16)));
    }

    /** 바둑판 모양 켜짐? (2.0.55, 기본 켜짐) */
    boolean gridOn() {
        return Prefs.menuGrid(a.prefs);
    }

    /** 창 폭 (dp) — 바둑판 칸 수·카드 폭을 정할 때 */
    private int screenWidthDp() {
        int screen = a.getResources().getDisplayMetrics().widthPixels;
        if (a.rootView != null && a.rootView.getWidth() > 0) screen = a.rootView.getWidth();
        return Math.round(screen / a.getResources().getDisplayMetrics().density);
    }

    /** 모양(바둑판↔목록)을 바꾼 뒤 카드를 새 모양·새 폭으로 다시 연다 (2.0.55) */
    void reopen() {
        hide();
        showPopup();
    }

    /** 오른쪽 여백 (1.0.88 그대로 8dp) */
    private int popupSideMargin() {
        return a.dp(8);
    }

    /** 화면(창) 높이 — 배치가 끝났으면 실제 창 높이, 아니면 화면 크기 */
    private int screenHeight() {
        int h = a.rootView != null ? a.rootView.getHeight() : 0;
        return h > 0 ? h : a.getResources().getDisplayMetrics().heightPixels;
    }

    /** 하단 바 높이 — 아직 못 쟀으면 하단 칸 최소 높이(56dp)로 본다 */
    private int bottomBarHeight() {
        int h = a.bottomBar != null ? a.bottomBar.getHeight() : 0;
        return h > 0 ? h : a.dp(MenuLayout.BAR_MIN_DP);
    }
    /** 하단 바 윗변의 화면 y — 재지 못했으면 -1 */
    private int bottomBarTopY() {
        if (a.bottomBar == null || a.bottomBar.getHeight() <= 0) return -1;
        int[] loc = new int[2];
        a.bottomBar.getLocationInWindow(loc);
        return loc[1];
    }

    /** 하단 바가 지금 화면에 자리를 차지하고 있는지 (⛶ 전체 페이지에서는 내려가 비운다) */
    private boolean bottomBarShown() {
        return a.bottomBar != null && a.bottomBar.isShown();
    }

    /**
     * 카드 아래 끝이 놓일 화면 y — 하단 바 위 8dp, 하단 바가 내려가 있으면 시스템 내비게이션 바 위 8dp (1.0.101).
     * 하단 바가 안 보이면 그 높이까지 빼지 않는다(자리를 비웠으니까) — 대신 내비게이션 바 위에서 멈춘다.
     */
    private int cardBottomY() {
        boolean shown = bottomBarShown();
        return MenuLayout.cardBottomY(screenHeight(), a.sysInsets[3],
                shown ? bottomBarTopY() : -1, shown ? bottomBarHeight() : 0,
                a.dp(MenuLayout.GAP_DP));
    }

    /**
     * 카드가 쓸 수 있는 세로 길이 (상태바 아래 8dp ~ 하단 바 위 8dp).
     * 여기에 최소값을 두지 않는다 — 자리가 모자라면 카드가 작아질지언정 하단 바를 덮지 않는다 (1.0.101).
     */
    private int popupMaxHeight() {
        return MenuLayout.maxHeight(a.sysInsets[1], cardBottomY(), a.dp(MenuLayout.GAP_DP));
    }

    /** 카드 아래 끝이 하단 바 바로 위에 오게 하는 거리 */
    private int popupBottomOffset() {
        return MenuLayout.bottomOffset(screenHeight(), cardBottomY());
    }

    /**
     * 카드 머리: 파비콘(없으면 첫 글자 원) + 페이지 제목·도메인 + 공유.
     * 홈 화면일 때는 홈 표시(집 아이콘 + "홈")만 — 홈은 공유할 주소가 없다.
     */
    private View header(boolean home) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(a.dp(14), a.dp(12), a.dp(6), a.dp(10));

        row.addView(headerIcon(home), new LinearLayout.LayoutParams(a.dp(36), a.dp(36)));

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = a.dp(12);
        TextView title = new TextView(a);
        title.setText(headerTitle(home));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(a.color(R.color.on_surface));
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        TextView sub = new TextView(a);
        sub.setText(headerSubtitle(home));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(a.color(R.color.on_surface_variant));
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(title);
        texts.addView(sub);
        row.addView(texts, tlp);

        if (!home) {
            ImageView share = a.iconButton(R.drawable.ic_share, a.color(R.color.on_surface_variant), v -> {
                String url = a.web.getUrl();
                if (url == null || url.isEmpty()) url = a.currentUrl;
                hide();
                if (url != null && !url.isEmpty()) a.share(url);
            });
            share.setContentDescription("공유");
            row.addView(share, new LinearLayout.LayoutParams(a.dp(40), a.dp(40)));
        }
        return row;
    }

    /**
     * 하위 목록의 머리: ← (첫 화면으로) + 목록 이름 + ✕ (닫기).
     * 아래 시트가 따로 올라오지 않고 같은 카드의 머리만 바뀐다 (1.0.101).
     */
    private View drillHeader() {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(a.dp(4), a.dp(6), a.dp(4), a.dp(2));
        row.addView(a.iconButton(R.drawable.ic_back, a.color(R.color.on_surface_variant),
                        v -> backToMain()),
                new LinearLayout.LayoutParams(a.dp(40), a.dp(40)));
        TextView t = new TextView(a);
        t.setText(pageTitle());
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(a.color(R.color.on_surface));
        t.setSingleLine(true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = a.dp(2);
        row.addView(t, tlp);
        row.addView(a.iconButton(R.drawable.ic_close, a.color(R.color.on_surface_variant),
                        v -> hide()),
                new LinearLayout.LayoutParams(a.dp(40), a.dp(40)));
        return row;
    }

    private String pageTitle() {
        switch (page) {
            case PAGE_TOOLS: return "도구";
            case PAGE_VIDEO: return "영상";
            case PAGE_PAGE: return "페이지 설정";
            case PAGE_APP: return "앱 설정";
            default: return "";
        }
    }

    /** 파비콘(있으면) · 없으면 첫 글자 원 · 홈이면 집 아이콘 */
    private View headerIcon(boolean home) {
        FrameLayout box = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(a.color(R.color.accent_soft));
        box.setBackground(bg);
        Bitmap fav = home ? null : a.webView.favicon();
        if (fav != null) {
            ImageView iv = new ImageView(a);
            iv.setImageBitmap(fav);
            iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            iv.setPadding(a.dp(5), a.dp(5), a.dp(5), a.dp(5));
            box.addView(iv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else if (home) {
            ImageView ic = new ImageView(a);
            ic.setImageResource(R.drawable.ic_home);
            ic.setColorFilter(a.accent());
            ic.setScaleType(ImageView.ScaleType.CENTER);
            ic.setPadding(a.dp(9), a.dp(9), a.dp(9), a.dp(9));
            box.addView(ic, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            TextView t = new TextView(a);
            t.setText(firstLetter());
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setTextColor(a.accent());
            t.setGravity(Gravity.CENTER);
            box.addView(t, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return box;
    }

    /** 파비콘이 없을 때 쓸 첫 글자 (도메인의 첫 글자 — google.com → G) */
    private String firstLetter() {
        String h = hostOf(a.currentUrl);
        if (h.isEmpty()) h = headerTitle(false);
        for (int i = 0; i < h.length(); i++) {
            char c = h.charAt(i);
            if (Character.isLetterOrDigit(c)) return String.valueOf(c).toUpperCase();
        }
        return "•";
    }

    private String headerTitle(boolean home) {
        if (home) return "홈";
        String t = a.web.getTitle();
        if (t == null || t.trim().isEmpty()) {
            String h = hostOf(a.currentUrl);
            return h.isEmpty() ? "페이지" : h;
        }
        t = t.trim();
        return t.length() > 44 ? t.substring(0, 44) + "…" : t;
    }

    private String headerSubtitle(boolean home) {
        return home ? "내 브라우저 홈" : hostOf(a.currentUrl);
    }

    private String hostOf(String url) {
        if (url == null || MainActivity.isHome(url)) return "";
        String h = ShortcutFolderStore.Pure.host(url);
        return h == null ? "" : h;
    }

    /** 머리 아래 실선 */
    private View solidLine() {
        View v = new View(a);
        v.setBackgroundColor(a.color(R.color.outline));
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, a.dp(0.6f))));
        return v;
    }

    /** 목록의 구획을 나누는 가로 점선 (크롬 더보기처럼) */
    private View dottedLine() {
        View v = new View(a);
        v.setBackground(new DottedLine(a.color(R.color.outline), Math.max(1, a.dp(1)),
                a.dp(2), a.dp(3), a.dp(16)));
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(9)));
        return v;
    }

    /** 가로 점선을 그리는 Drawable (구분선 용도) */
    private static final class DottedLine extends Drawable {
        private final Paint paint = new Paint();
        private final int inset;

        DottedLine(int color, int width, int dash, int gap, int inset) {
            this.inset = inset;
            paint.setColor(color);
            paint.setStrokeWidth(width);
            paint.setStyle(Paint.Style.STROKE);
            paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{dash, gap}, 0));
        }

        @Override
        public void draw(Canvas c) {
            float y = getBounds().height() / 2f;
            c.drawLine(getBounds().left + inset, y, getBounds().right - inset, y, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            paint.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /**
     * 첫 화면 맨 아래 버전 줄 (2.0.85, 사용자 스크린샷) — `내 브라우저 2.0.85-ag` 옆에 `[업데이트 확인]` 칩.
     * 줄 아무 곳이나 누르면 더보기 카드를 닫고 update-list(versions.json)에서 새 버전을 확인한다
     * (조회·결과 카드·다운로드는 {@link UpdateChecker}). 목록형·바둑판형 모두 이 줄을 쓴다.
     */
    private View versionLine() {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(a.dp(12), a.dp(4), a.dp(12), a.dp(10));
        row.setClickable(true);
        row.setFocusable(true);
        TypedValue tv = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setBackgroundResource(tv.resourceId);

        TextView ver = new TextView(a);
        ver.setText("내 브라우저 " + versionName());
        ver.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        ver.setTextColor(a.color(R.color.on_surface_variant));
        ver.setSingleLine(true);
        row.addView(ver);

        // 2.0.85: 누를 수 있는 '업데이트 확인' 칩 (옅은 강조색 바탕 + 강조색 테두리·글자)
        TextView chip = new TextView(a);
        chip.setText(UpdateChecker.Pure.UPDATE_LABEL);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setTextColor(a.accent());
        chip.setGravity(Gravity.CENTER);
        chip.setSingleLine(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(a.dp(10));
        bg.setColor(a.accentSoft());
        bg.setStroke(Math.max(1, a.dp(0.6f)), a.accent());
        chip.setBackground(bg);
        chip.setPadding(a.dp(8), a.dp(3), a.dp(8), a.dp(3));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = a.dp(8);
        row.addView(chip, clp);

        View.OnClickListener go = v -> {
            hide();
            update.check();
        };
        row.setOnClickListener(go);
        chip.setOnClickListener(go);
        row.setContentDescription("내 브라우저 " + versionName() + ", " + UpdateChecker.Pure.UPDATE_LABEL);
        return row;
    }

    /**
     * 카드 첫 화면 — 크게 네 덩어리로 압축했다 (1.0.101).
     * 이 페이지(주소창 숨김) · 도구/영상/페이지 설정 · 토글 둘 · 앱 설정.
     * 읽어주기·번역·AI 질문·자동 스크롤·데스크톱 사이트·글자 크기·도구 설정은 모두 `도구` 안으로,
     * 테마·방문기록 지우기는 `앱 설정` 안으로 들어가 첫 화면에는 한 줄씩만 남는다.
     */
    private LinearLayout buildMain() {
        LinearLayout body = SheetUi.body(a);
        boolean home = MainActivity.isHome(a.currentUrl);
        // 2.0.67: 인스타그램을 볼 때만 맨 위에 '인스타그램 설정' (주소창 버튼과 같은 카드)
        if (LinkRouter.isInstagram(a.currentUrl)) {
            body.addView(SheetUi.row(a, R.drawable.ic_tune, "인스타그램 설정",
                    a.igLayout.fullOn() ? "영상 전체 보이기" : "영상 꽉 채우기", true, v -> {
                        hide();
                        a.igLayout.showCard();
                    }));
            body.addView(dottedLine());
        }
        if (!home) {
            body.addView(SheetUi.row(a, R.drawable.ic_fullscreen, "주소창 숨김", "전체화면으로 보기", false,
                    v -> dialogs.pick(M_IMMERSIVE)));
            body.addView(dottedLine());
        }
        body.addView(SheetUi.row(a, R.drawable.ic_tools, "도구", toolsSummary(), true,
                v -> dialogs.pick(M_TOOL_SET)));
        body.addView(SheetUi.row(a, R.drawable.ic_play, "영상", videoSummary(), true,
                v -> dialogs.pick(M_VIDEO)));
        body.addView(SheetUi.row(a, R.drawable.ic_settings, "페이지 설정", pageSummary(), true,
                v -> dialogs.pick(M_PAGE)));
        body.addView(SheetUi.row(a, R.drawable.ic_tools, "확장 기능", a.extensions.menuSummary(), true, v -> {
            hide();
            a.extensions.show();
        }));
        body.addView(dottedLine());
        body.addView(toggleRow(M_ADBLOCK, R.drawable.ic_shield, "광고 차단",
                () -> a.adblockOn, this::adblockSummary));
        // 1.0.2 — 광고가 뜰 때 한 번 눌러 최근 요청 300건 + DOM 광고 의심 요소를 뽑아 보내는 버튼
        body.addView(SheetUi.row(a, R.drawable.ic_shield, "광고 데이터 추출",
                "광고가 뜰 때 눌러 주세요 · 최근 요청 300건 + DOM", false,
                v -> dialogs.pick(M_ADBLOCK_EXPORT)));
        body.addView(toggleRow(M_BGPLAY, R.drawable.ic_play, "백그라운드 재생",
                () -> a.bgPlayOn, () -> a.bgPlayOn ? "켜짐 · 앱을 나가도 계속" : "꺼짐"));
        body.addView(dottedLine());
        body.addView(SheetUi.row(a, R.drawable.ic_settings, "앱 설정", appSummary(), true,
                v -> dialogs.pick(M_APP)));
        body.setPadding(0, a.dp(4), 0, 0);
        return body;
    }

    /**
     * 그 자리에서 켜고 끄는 줄 — 카드 안의 토글 (1.0.101).
     * 예전 `switchRow`는 팝업을 닫고 처리했는데, 이제 팝업을 연 채로 스위치·요약을 그 자리에서 고친다.
     */
    LinearLayout toggleRow(int id, int icon, String title, BooleanSupplier on, Supplier<String> summary) {
        Switch sw = SheetUi.toggle(a, on.getAsBoolean());
        LinearLayout[] holder = new LinearLayout[1];
        LinearLayout r = SheetUi.row(a, icon, title, summary.get(), false, v -> {
            dialogs.handle(id);
            sw.setChecked(on.getAsBoolean());
            TextView sum = SheetUi.summaryOf(holder[0]);
            if (sum != null) sum.setText(summary.get());
        });
        holder[0] = r;
        r.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    /** '이 페이지 바로가기' — 별 아이콘 + 지금 담겨 있는지 (페이지 설정 안) */
    LinearLayout bookmarkRow() {
        ShortcutFolderStore.Pure.Item it = a.shortcuts.store.find(a.currentUrl);
        boolean saved = it != null;
        String sum = saved ? "담김" : "주소창의 ☆과 같아요";
        return SheetUi.row(a, saved ? R.drawable.ic_star_on : R.drawable.ic_star,
                saved ? "이 페이지 바로가기 빼기" : "이 페이지 바로가기 담기", sum, false, v -> {
                    hide();
                    a.shortcuts.toggleCurrent();
                });
    }

    private String adblockSummary() {
        if (MainActivity.isHome(a.currentUrl)) return a.adblockOn ? "켜짐" : "꺼짐";
        return a.adblockOn ? "켜짐 · 이 페이지 " + a.adblock.blockedOnPage.get() + "개 막음" : "꺼짐";
    }

    /** 도구 줄 요약 — 켜져 있는 도구 (없으면 무엇이 들어 있는지) */
    private String toolsSummary() {
        return a.tools.summary();
    }

    String videoSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append(PlaybackSpeed.Pure.name(a.speed.current()));
        sb.append(" · ").append(a.videoFx.isOn() ? "색감 조절 켬" : "이어보기 " + (a.ytResume.isOn() ? "켬" : "끔"));
        return sb.toString();
    }

    String textZoomSummary() {
        boolean home = MainActivity.isHome(a.currentUrl);
        if (home) return "모든 사이트 기본 " + Prefs.textZoom(a.prefs) + "%";
        String site = a.siteZoom.siteName(a.currentUrl);
        int cur = a.siteZoom.zoomFor(a.currentUrl);
        return (site == null ? "" : site + " ") + cur + "%";
    }

    /** 바둑판 칸용 짧은 글자 크기 — "120%"만 (2.0.65: 사이트 이름까지 넣으면 칸에서 "youtube.co…"로 잘렸다) */
    int textZoomPercent() {
        return MainActivity.isHome(a.currentUrl) ? Prefs.textZoom(a.prefs) : a.siteZoom.zoomFor(a.currentUrl);
    }

    String pageSummary() {
        return (a.adblockOn ? "광고 차단 켬" : "광고 차단 끔") + " · "
                + (Prefs.desktop(a.prefs) ? "PC 버전" : "휴대폰 버전");
    }

    String appSummary() {
        return a.engineName() + " · " + a.uiThemeName();
    }

    // ------------------------------------------------------------------ 방패 대화상자

    /** 방패(광고 차단) 안내 창 — 창 자체는 MenuDialogs */
    void showShieldDialog() {
        dialogs.showShieldDialog();
    }

    void toggleAdblock() {
        a.adblockOn = !a.adblockOn;
        a.prefs.edit().putBoolean(Prefs.ADBLOCK, a.adblockOn).apply();
        a.toast(a.adblockOn ? "광고 차단을 켰어요" : "광고 차단을 껐어요");
        a.web.reload();
    }

    /** 설치된 APK의 versionName ("1.0." + 빌드 번호, app/build.gradle) */
    @SuppressWarnings("deprecation")
    String versionName() {
        try {
            String v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
            return v == null ? "?" : v;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    // ------------------------------------------------------------------ 항목 처리

    /** 예전 PopupMenu 리스너 (직접 부르는 곳은 없지만, 남겨 두면 외부에서 그대로 쓸 수 있음) */
    boolean onMenuItem(MenuItem item) {
        return dialogs.handle(item.getItemId());
    }

    // ------------------------------------------------------------------ 알림 (Feature)

    @Override
    public void onThemeChanged() {
        // 테마가 바뀌면 팝업·카드를 닫는다 (열어 둔 채 색이 바뀌면 강조색이 낡은 채로 남고,
        // 고르기 창이 닫힌 자리에 첫 화면이 갑자기 다시 뜨는 것처럼 보이기 때문)
        if (isOpen()) hide();
    }

    @Override
    public void onUrlChanged(String url) {
        // 페이지가 바뀌면 머리(제목·도메인·파비콘)가 낡으므로 닫는다
        if (pop != null && pop.isShowing()) hide();
    }

    @Override
    public void onScreenChanged() {
        if (pop != null && pop.isShowing()) hide();
        dialogs.relayout();
    }

    @Override
    public boolean onBack() {
        if (!isOpen()) return false;
        if (backToMain()) return true;   // 하위 목록이면 첫 화면으로 (1.0.101)
        hide();
        return true;
    }

    @Override
    public void onDestroy() {
        hide();
    }
}
