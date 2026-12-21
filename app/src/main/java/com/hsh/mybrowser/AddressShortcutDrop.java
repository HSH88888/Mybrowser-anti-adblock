package com.hsh.mybrowser;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 주소창 즐겨찾기(바로가기) 드롭다운 (2.0.82 — 삼성 인터넷 스타일).
 *
 * <p>주소창을 누르면 그 바로 아래에 둥근 카드 패널이 내려오고, 저장된 바로가기·폴더를
 * <b>개수 제한 없이</b> 격자로 보여 준다. 항목이 1,000개를 넘어도 부드럽게 스크롤되도록
 * 안드로이드 기본 {@link GridView} + ViewHolder 재활용을 쓴다(외부 라이브러리 없음 — 순수 Java 유지).
 *
 * <ul>
 *   <li>열 수: 폰 세로 4~5열, 넓은 화면(폭 600dp 이상) 6~8열 — {@link Pure#columns(int)}</li>
 *   <li>높이: 화면 가용 높이의 66%(요청 62~70%)를 넘지 않고 그 안에서 스크롤 — {@link Pure#maxPanelHeight(int)}</li>
 *   <li>포커스 직후(URL 전체 선택 상태) = 전체 목록 → 글자를 치면 실시간 필터(맞는 것 0개면 패널 숨김)</li>
 *   <li>폴더를 누르면 그 폴더 안으로 들어가고 `← 전체`로 돌아온다</li>
 *   <li>바로가기 탭 = 즉시 이동 + 패널 닫힘 + 키보드 내림 · `편집` = 격자 그대로 편집 모드(2.0.83: 빨간 ✕ 배지로 바로 삭제, `완료`로 끝냄)</li>
 *   <li>바깥 어두운 영역 터치 · 뒤로 가기(BackOrder.PANEL) = 드롭다운만 닫힘</li>
 * </ul>
 *
 * <p>연결은 최소한만: MainActivity 필드·features 한 줄, BrowserBars의 포커스/텍스트 변경 훅 두 줄.
 * 시스템바·바 핵심 파일(ThemeHelper·FullscreenBar·VideoControls)은 건드리지 않는다.
 * 화면은 Dialog가 아니라 rootView 위에 얹는 겹침 뷰다 — Dialog는 입력 포커스를 빼앗아 주소창·키보드가 닫히기 때문.
 *
 * <p>2.0.83 — 마지막 줄 두 줄 제목이 잘리던 것 수정(칸 높이 104dp, 이름 글자를 dp 고정, 격자 상하 패딩을
 * 높이 계산에 포함) + `편집`을 누르면 기존 시트 대신 이 격자 그대로 편집 모드(빨간 ✕ 배지로 바로 삭제,
 * `완료`로 끝냄, 뒤로 가기는 편집만 먼저 해제).
 *
 * <p>순수 로직은 {@link Pure}(안드로이드 import 없음) — tests/AddressShortcutDropCheck.java가 JDK로 확인.
 */
final class AddressShortcutDrop implements Feature {
    final MainActivity a;
    final ShortcutFolderStore store;

    /**
     * 격자 한 칸 높이 — 위 패딩 8 + 아이콘 46 + 아이콘·이름 간격 5 + 이름 2줄 32 + 아래 패딩 4 = 95dp에 여유.
     * 2.0.83: 94dp는 글자 크기가 커지면 두 줄 제목 아래가 잘려 104dp로 올렸다.
     */
    static final int ROW_H_DP = 104;
    static final int ICON_DP = 46;
    static final int SPACING_DP = 4;
    /** 이름 두 줄 영역 높이 — dp 고정 글자 11.5dp 두 줄(약 27dp)이 넉넉히 들어가는 크기 (2.0.83) */
    static final int NAME_H_DP = 32;
    /** 격자 위아래 패딩 — Pure.gridHeight 계산에도 포함한다 (2.0.83) */
    static final int GRID_PAD_DP = 2;
    /** 편집 중 아이콘 오른쪽 위 빨간 ✕ 배지 지름 */
    static final int BADGE_DP = 18;
    /** 패널 좌우 여백 (화면 가장자리에서) */
    static final int OUTER_DP = 8;
    /** 주소창(topBar) 아래 간격 */
    static final int TOP_GAP_DP = 4;
    /** 패널 머리·아래 버튼 높이 — 최대 높이 계산에 쓰는 기본값 (실제 측정값이 있으면 그 값을 쓴다) */
    static final int HEADER_DP = 34;
    static final int FOOTER_DP = 38;

    /** rootView 위 겹침 뷰 (스크림 + 패널) */
    private FrameLayout container;
    private LinearLayout panel;
    private LinearLayout header;
    private LinearLayout footer;
    private TextView titleText;
    private TextView countText;
    private TextView backChip;
    private TextView addBtn;
    private TextView editBtn;
    private GridView grid;
    private Adapter adapter;

    /** 주소창에 포커스가 들어와 있는 동안 true (포커스를 잃으면 false) */
    private boolean activeSession = false;
    /** 드롭다운 패널이 지금 보이는지 */
    private boolean open = false;
    /** 포커스 직후 주소창에 있던 원래 글자 — 이 글자 그대로면 전체 목록 (URL 전체 선택 상태) */
    private String baseline = "";
    /** 지금 입력으로 거르는 검색어 ("" = 필터 없음) */
    private String query = "";
    /** 폴더 안을 보고 있으면 그 이름 ("" = 전체/홈) */
    private String browseFolder = "";
    /** 격자 그대로 편집 중인지 — 편집 버튼을 누르면 켜지고 완료·닫기에서 꺼진다 (2.0.83) */
    private boolean editMode = false;
    /** 다음 render()에서 격자 스크롤 자리를 그대로 둘지 — 편집 중 삭제·편집↔완료 때 맨 위로 튀지 않게 (2.0.84) */
    private boolean keepScroll = false;

    private List<ShortcutFolderStore.Pure.Item> allItems = new ArrayList<>();
    private List<ShortcutFolderStore.Pure.Item> shown = new ArrayList<>();
    private int cols = 4;

    AddressShortcutDrop(MainActivity a) {
        this.a = a;
        this.store = new ShortcutFolderStore(a);
    }

    // ------------------------------------------------------------------ BrowserBars 훅 (포커스·텍스트 변경)

    /** 주소창 포커스가 들어오면 드롭다운을 내리고, 잃으면 닫는다 (BrowserBars.setOnFocusChangeListener가 부름) */
    void onAddressFocus(boolean hasFocus) {
        if (hasFocus) {
            if (a.urlBar == null) return;
            // 포커스 직후에는 URL이 전부 선택돼 있다 — 이 상태에서는 전체 즐겨찾기를 보여 준다
            baseline = a.urlBar.getText() == null ? "" : a.urlBar.getText().toString();
            query = "";
            browseFolder = "";
            activeSession = true;
            showPanel();
        } else {
            hidePanel();
        }
    }

    /** 주소창 글자가 바뀌면 실시간 필터 (매칭 0개면 패널만 숨김 — 계속 타이핑할 수 있게) */
    void onAddressTextChanged(String text) {
        if (!activeSession || a.urlBar == null || !a.urlBar.hasFocus()) return;
        query = Pure.queryFor(baseline, text);
        List<ShortcutFolderStore.Pure.Item> list = Pure.view(allItems, browseFolder, query);
        if (list.isEmpty()) {
            if (open) hidePanelOnly();
            return;
        }
        if (!open) showPanel();
        else render();
    }

    // ------------------------------------------------------------------ 패널 열기·닫기

    private void refreshAll() {
        allItems = store.all();
    }

    private void showPanel() {
        if (a.rootView == null || a.urlBar == null) return;
        refreshAll();
        if (!browseFolder.isEmpty() && !ShortcutFolderStore.Pure.hasFolder(allItems, browseFolder)) {
            browseFolder = "";
        }
        if (Pure.view(allItems, browseFolder, query).isEmpty()) {
            if (open) hidePanelOnly();
            return;
        }
        buildContainer();
        open = true;
        render();
    }

    /** 드롭다운만 닫는다 (주소창 포커스·키보드는 그대로 — 바깥 터치·뒤로 가기) */
    private void hidePanelOnly() {
        removeContainer();
    }

    /** 포커스를 잃거나 페이지로 이동할 때 — 세션까지 끝낸다 */
    private void hidePanel() {
        removeContainer();
        activeSession = false;
        baseline = "";
        query = "";
        browseFolder = "";
    }

    private void removeContainer() {
        if (container != null && a.rootView != null) a.rootView.removeView(container);
        container = null;
        panel = null;
        header = null;
        footer = null;
        titleText = null;
        countText = null;
        backChip = null;
        addBtn = null;
        editBtn = null;
        grid = null;
        adapter = null;
        shown = new ArrayList<>();
        open = false;
        editMode = false;
    }

    // ------------------------------------------------------------------ 화면 만들기

    private void buildContainer() {
        int rootW = a.rootView.getWidth();
        int rootH = a.rootView.getHeight();
        if (rootW <= 0) rootW = a.getResources().getDisplayMetrics().widthPixels;
        if (rootH <= 0) rootH = a.getResources().getDisplayMetrics().heightPixels;
        float density = a.getResources().getDisplayMetrics().density;
        cols = Pure.columns(Math.round(rootW / density));

        FrameLayout c = new FrameLayout(a);
        // 바깥 어두운 영역 — 누르면 드롭다운만 닫힘
        View scrim = new View(a);
        scrim.setBackgroundColor(0x66000000);
        scrim.setOnClickListener(v -> hidePanelOnly());
        c.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        panel = new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        if (a.noir()) {
            panel.setBackground(Leather.card(a));
        } else {
            GradientDrawable g = new GradientDrawable();
            g.setColor(a.color(R.color.surface));
            g.setCornerRadius(a.dp(20));
            g.setStroke(Math.max(1, a.dp(1)), a.color(R.color.outline));
            panel.setBackground(g);
        }
        panel.setElevation(a.dp(12));
        panel.setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(8));
        panel.setClickable(true);

        // 머리: [← 전체](폴더 안일 때만) · 제목 · 개수
        header = new LinearLayout(a);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(a.dp(HEADER_DP));
        backChip = new TextView(a);
        backChip.setText("← 전체");
        backChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        backChip.setTypeface(Typeface.DEFAULT_BOLD);
        backChip.setTextColor(a.accent());
        backChip.setGravity(Gravity.CENTER);
        backChip.setPadding(a.dp(10), a.dp(4), a.dp(10), a.dp(4));
        backChip.setBackground(SheetUi.round(a, a.color(R.color.accent_soft), 13));
        backChip.setOnClickListener(v -> {
            browseFolder = "";
            render();
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.rightMargin = a.dp(8);
        header.addView(backChip, blp);
        titleText = SheetUi.heading(a, "즐겨찾기", 15.5f);
        header.addView(titleText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        countText = SheetUi.caption(a, "");
        header.addView(countText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 격자 — GridView가 보이는 칸만 만들고 스크롤에서 재활용한다 (1,000개 이상도 부드럽게)
        adapter = new Adapter();
        grid = new GridView(a);
        grid.setNumColumns(cols);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(a.dp(SPACING_DP));
        grid.setHorizontalSpacing(0);
        grid.setClipToPadding(false);
        grid.setPadding(0, a.dp(GRID_PAD_DP), 0, a.dp(GRID_PAD_DP));
        grid.setVerticalScrollBarEnabled(false);
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < shown.size()) onItem(shown.get(position));
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(ROW_H_DP));
        glp.topMargin = a.dp(6);
        panel.addView(grid, glp);

        // 아래: [+ 현재 페이지 추가](담을 수 있을 때만) · [편집]
        footer = new LinearLayout(a);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        addBtn = SheetUi.button(a, "+ 현재 페이지 추가", a.color(R.color.surface_variant),
                a.color(R.color.on_surface), v -> addCurrent());
        addBtn.setPadding(a.dp(14), 0, a.dp(14), 0);
        footer.addView(addBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, a.dp(FOOTER_DP)));
        footer.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        editBtn = SheetUi.button(a, "편집", a.color(R.color.accent_soft), a.accent(), v -> {
            // 2.0.83: 기존 시트로 넘어가지 않고 이 격자 그대로 편집 모드를 켜고 끈다
            keepScroll = true;
            editMode = !editMode;
            render();
        });
        editBtn.setPadding(a.dp(18), 0, a.dp(18), 0);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, a.dp(FOOTER_DP));
        elp.leftMargin = a.dp(8);
        footer.addView(editBtn, elp);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = a.dp(4);
        panel.addView(footer, flp);

        // 주소창 바로 아래에 — 컨테이너 위쪽을 주소창 아래로 잘라 주소창은 그대로 만질 수 있게
        int[] rootLoc = new int[2];
        int[] barLoc = new int[2];
        a.rootView.getLocationInWindow(rootLoc);
        a.topBar.getLocationInWindow(barLoc);
        int topMargin = (barLoc[1] - rootLoc[1]) + a.topBar.getHeight() + a.dp(TOP_GAP_DP);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.leftMargin = a.dp(OUTER_DP);
        plp.rightMargin = a.dp(OUTER_DP);
        c.addView(panel, plp);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        clp.topMargin = topMargin;
        c.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            // 키보드가 올라와 root가 줄면(=가용 높이가 바뀌면) 격자 높이를 다시 맞춘다
            if (b - t != ob - ot) layoutGrid();
        });
        container = c;
        a.rootView.addView(c, clp);
    }

    /** 어댑터·머리·아래 버튼·격자 높이를 지금 상태로 다시 그린다 */
    private void render() {
        if (panel == null || !open) return;
        List<ShortcutFolderStore.Pure.Item> list = Pure.view(allItems, browseFolder, query);
        if (list.isEmpty()) {
            hidePanelOnly();
            return;
        }
        shown = list;
        boolean filtering = !query.isEmpty();
        boolean inFolder = !filtering && !browseFolder.isEmpty();
        backChip.setVisibility(inFolder ? View.VISIBLE : View.GONE);
        titleText.setText(Pure.titleText(filtering, inFolder, browseFolder, editMode));
        countText.setText(list.size() + "개");
        editBtn.setText(Pure.editLabel(editMode));

        int keepFirst = grid.getFirstVisiblePosition();
        int keepTop = grid.getChildCount() > 0 ? grid.getChildAt(0).getTop() : 0;

        adapter.setItems(list);
        if (keepScroll) {
            // 2.0.84: 편집 중 삭제·완료는 보던 자리를 그대로 — 한 화면씩 순서대로 지울 수 있게
            grid.setSelectionFromTop(keepFirst, keepTop);
            keepScroll = false;
        } else {
            grid.setSelection(0);
        }

        String url = a.currentUrl;
        boolean canAdd = url != null && !url.isEmpty() && !MainActivity.isHome(url)
                && ShortcutFolderStore.Pure.find(allItems, url) == null;
        // 2.0.83: 편집 중에는 담기 버튼을 숨긴다
        addBtn.setVisibility(canAdd && !editMode ? View.VISIBLE : View.GONE);

        layoutGrid();
    }

    /** 격자 높이 = 내용만큼, 단 패널 전체가 가용 높이의 66%를 넘지 않게 (넘으면 격자 안에서 스크롤) */
    private void layoutGrid() {
        if (grid == null || container == null) return;
        int available = container.getHeight();
        if (available <= 0) available = a.getResources().getDisplayMetrics().heightPixels;
        int maxPanel = Pure.maxPanelHeight(available);
        int headerH = header != null && header.getMeasuredHeight() > 0 ? header.getMeasuredHeight() : a.dp(HEADER_DP);
        int footerH = footer != null && footer.getMeasuredHeight() > 0 ? footer.getMeasuredHeight() : a.dp(FOOTER_DP);
        int fixed = a.dp(8 + 8) + headerH + footerH + a.dp(6 + 4);
        int maxGrid = Math.max(a.dp(88), maxPanel - fixed);
        int h = Pure.gridHeight(shown.size(), cols, a.dp(ROW_H_DP), a.dp(SPACING_DP),
                a.dp(GRID_PAD_DP), maxGrid);
        ViewGroup.LayoutParams lp = grid.getLayoutParams();
        if (lp != null && lp.height != h) {
            lp.height = h;
            grid.setLayoutParams(lp);
        }
    }

    // ------------------------------------------------------------------ 조작

    private void onItem(ShortcutFolderStore.Pure.Item it) {
        if (editMode) {
            // 2.0.83: 편집 중 폴더 타일은 안으로 들어가 안의 항목도 지울 수 있게, 바로가기는 누르는 즉시 삭제
            if (it.dir) {
                browseFolder = it.name;
                render();
            } else {
                deleteShortcut(it);
            }
            return;
        }
        if (it.dir) {
            browseFolder = it.name;
            render();
            return;
        }
        String url = it.url;
        hidePanel();
        if (a.urlBar != null) a.urlBar.clearFocus();
        if (a.bars != null) a.bars.hideKeyboard();
        if (url != null && !url.isEmpty()) a.web.loadUrl(url);
    }

    /** 지금 페이지를 마지막에 쓴 폴더(없으면 홈)에 담기 */
    private void addCurrent() {
        String url = a.currentUrl;
        if (url == null || url.isEmpty() || MainActivity.isHome(url)) return;
        String folder = ShortcutFolderStore.Pure.folderOrHome(allItems, Prefs.shortcutFolder(a.prefs));
        boolean ok = store.add(a.web.getTitle(), url, folder);
        if (ok) {
            a.prefs.edit().putString(Prefs.SHORTCUT_STAR_FOLDER, folder).apply();
            a.toast(folder.isEmpty() ? "홈 바로가기에 추가했어요" : "'" + folder + "' 폴더에 추가했어요");
            a.shortcuts.refreshStar();
        }
        refreshAll();
        render();
    }

    /** 편집 중 아이콘의 ✕ 배지 — 폴더는 폴더만 지우고(안의 사이트는 홈으로), 바로가기는 지운다 (2.0.83) */
    private void deleteByBadge(ShortcutFolderStore.Pure.Item it) {
        if (!editMode) return;
        if (it.dir) {
            if (browseFolder.equals(it.name)) browseFolder = "";
            keepScroll = true;
            store.removeFolder(it.name);
            afterDelete();
            return;
        }
        deleteShortcut(it);
    }

    /** 바로가기 하나 지우기 — 저장소.remove(url) 뒤 별·목록·화면을 바로 맞춘다 (2.0.83) */
    private void deleteShortcut(ShortcutFolderStore.Pure.Item it) {
        keepScroll = true;
        store.remove(it.url);
        afterDelete();
    }

    private void afterDelete() {
        a.shortcuts.refreshStar();
        refreshAll();
        render();
    }

    // ------------------------------------------------------------------ Feature 알림

    @Override
    public void onUrlChanged(String url) {
        if (open) {
            refreshAll();
            render();
        }
    }

    @Override
    public void onScreenChanged() {
        // 폴드를 펴고 접으면 열 수·높이·위치를 다시 (화면을 다시 만들지 않으므로)
        if (container == null) return;
        boolean wasOpen = open;
        removeContainer();
        if (wasOpen && activeSession) showPanel();
    }

    @Override
    public void onThemeChanged() {
        hidePanel();
    }

    @Override
    public void onDestroy() {
        hidePanel();
    }

    @Override
    public boolean onBack() {
        if (!open) return false;
        if (editMode) {
            // 2.0.83: 편집 중 뒤로 가기는 패널을 닫기 전에 편집만 먼저 끝낸다
            keepScroll = true;
            editMode = false;
            render();
            return true;
        }
        hidePanelOnly();   // 드롭다운만 닫힘 (주소창·키보드는 그대로)
        return true;
    }

    // ------------------------------------------------------------------ 어댑터 · 칸 (ViewHolder 재활용)

    private final class Adapter extends BaseAdapter {
        private List<ShortcutFolderStore.Pure.Item> items = new ArrayList<>();

        void setItems(List<ShortcutFolderStore.Pure.Item> list) {
            items = list == null ? new ArrayList<>() : list;
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public ShortcutFolderStore.Pure.Item getItem(int position) {
            return items.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Holder h;
            if (convertView == null) {
                h = new Holder();
                convertView = h.root;
                convertView.setTag(h);
            } else {
                h = (Holder) convertView.getTag();
            }
            h.bind(items.get(position));
            return convertView;
        }
    }

    /** 한 칸 — 둥근 아이콘(파비콘/첫 글자, 폴더면 폴더 아이콘) + 이름(2줄 말줄임) */
    private final class Holder {
        final LinearLayout root;
        final FrameLayout iconBox;
        final GradientDrawable iconBg;
        final GradientDrawable folderBg;
        final TextView letter;
        final ImageView fav;
        final ImageView folderIcon;
        final TextView name;
        final TextView deleteBadge;

        Holder() {
            root = new LinearLayout(a);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setGravity(Gravity.CENTER_HORIZONTAL);
            root.setPadding(a.dp(2), a.dp(8), a.dp(2), a.dp(4));
            root.setLayoutParams(new AbsListView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, a.dp(ROW_H_DP)));
            TypedValue tv = new TypedValue();
            a.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
            root.setBackgroundResource(tv.resourceId);

            float radius = ICON_DP * 0.3f;
            iconBg = new GradientDrawable();
            iconBg.setColor(a.color(R.color.surface_variant));
            iconBg.setCornerRadius(a.dp(radius));
            folderBg = new GradientDrawable();
            folderBg.setColor(a.color(R.color.accent_soft));
            folderBg.setCornerRadius(a.dp(radius));

            iconBox = new FrameLayout(a);
            letter = new TextView(a);
            letter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            letter.setTypeface(Typeface.DEFAULT_BOLD);
            letter.setTextColor(a.color(R.color.on_surface));
            letter.setGravity(Gravity.CENTER);
            iconBox.addView(letter, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            fav = new ImageView(a);
            fav.setScaleType(ImageView.ScaleType.CENTER_CROP);
            fav.setClipToOutline(true);
            GradientDrawable fbg = new GradientDrawable();
            fbg.setColor(Color.WHITE);
            fbg.setCornerRadius(a.dp(radius));
            fav.setBackground(fbg);
            fav.setVisibility(View.INVISIBLE);
            iconBox.addView(fav, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            folderIcon = new ImageView(a);
            folderIcon.setImageResource(R.drawable.ic_folder);
            folderIcon.setColorFilter(a.accent());
            folderIcon.setScaleType(ImageView.ScaleType.CENTER);
            folderIcon.setVisibility(View.GONE);
            iconBox.addView(folderIcon, new FrameLayout.LayoutParams(a.dp(26), a.dp(26), Gravity.CENTER));

            // 편집 중에만 보이는 빨간 원형 ✕ 삭제 배지 — 아이콘 오른쪽 위 모서리 (2.0.83)
            deleteBadge = new TextView(a);
            deleteBadge.setText("✕");
            deleteBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
            deleteBadge.setIncludeFontPadding(false);
            deleteBadge.setTypeface(Typeface.DEFAULT_BOLD);
            deleteBadge.setTextColor(Color.WHITE);
            deleteBadge.setGravity(Gravity.CENTER);
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setShape(GradientDrawable.OVAL);
            badgeBg.setColor(0xFFE53935);
            deleteBadge.setBackground(badgeBg);
            deleteBadge.setVisibility(View.GONE);
            iconBox.addView(deleteBadge, new FrameLayout.LayoutParams(
                    a.dp(BADGE_DP), a.dp(BADGE_DP), Gravity.TOP | Gravity.END));

            root.addView(iconBox, new LinearLayout.LayoutParams(a.dp(ICON_DP), a.dp(ICON_DP)));

            name = new TextView(a);
            // 2.0.83: 시스템 글자 크기(sp)를 따라 커지면 두 줄 제목 아래가 잘려 dp 고정으로 바꿨다
            name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
            name.setIncludeFontPadding(false);
            name.setTextColor(a.color(R.color.on_surface));
            name.setGravity(Gravity.CENTER_HORIZONTAL);
            name.setMaxLines(2);
            name.setSingleLine(false);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setLineSpacing(0, 1.0f);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, a.dp(NAME_H_DP));
            nlp.topMargin = a.dp(5);
            root.addView(name, nlp);
        }

        void bind(ShortcutFolderStore.Pure.Item it) {
            root.setContentDescription(it.name);
            name.setText(it.name);
            deleteBadge.setVisibility(editMode ? View.VISIBLE : View.GONE);
            if (editMode) {
                deleteBadge.setOnClickListener(v -> deleteByBadge(it));
            } else {
                deleteBadge.setOnClickListener(null);
            }
            if (it.dir) {
                iconBox.setBackground(folderBg);
                folderIcon.setVisibility(View.VISIBLE);
                letter.setVisibility(View.GONE);
                fav.setImageDrawable(null);
                fav.setTag(null);
                fav.setVisibility(View.INVISIBLE);
                name.setTypeface(null, Typeface.BOLD);
                return;
            }
            iconBox.setBackground(iconBg);
            folderIcon.setVisibility(View.GONE);
            name.setTypeface(null, Typeface.NORMAL);
            letter.setText(ShortcutFolderStore.Pure.initial(it.name, it.url));
            String host = ShortcutFolderStore.Pure.host(it.url);
            fav.setTag(host);
            Bitmap cached = host.isEmpty() ? null : SheetUi.cachedIcon(host);
            if (cached != null) {
                fav.setImageBitmap(cached);
                fav.setVisibility(View.VISIBLE);
                letter.setVisibility(View.GONE);
            } else {
                fav.setImageDrawable(null);
                fav.setVisibility(View.INVISIBLE);
                letter.setVisibility(View.VISIBLE);
                if (!host.isEmpty() && !SheetUi.iconRecentlyFailed(host)) loadIcon(host, fav, letter);
            }
        }
    }

    // ------------------------------------------------------------------ 파비콘 (SheetUi 캐시 공유 + 재활용 보호)

    private static final ExecutorService ICONS = Executors.newFixedThreadPool(2);
    private static final java.util.Set<String> IN_FLIGHT =
            Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private void loadIcon(final String host, final ImageView img, final TextView letter) {
        if (!IN_FLIGHT.add(host)) return;
        final WeakReference<ImageView> ir = new WeakReference<>(img);
        final WeakReference<TextView> lr = new WeakReference<>(letter);
        ICONS.execute(() -> {
            try {
                if (ir.get() == null) return;
                final Bitmap b = SheetUi.fetchIconFor(host);
                if (b == null) {
                    SheetUi.markIconFailed(host);
                    return;
                }
                SheetUi.rememberIcon(host, b);
                final ImageView v = ir.get();
                final TextView t = lr.get();
                if (v == null || t == null) return;
                v.post(() -> {
                    // 스크롤로 다른 항목에 재활용된 칸이면 늦게 온 그림을 버린다
                    if (!host.equals(v.getTag())) return;
                    v.setImageBitmap(b);
                    v.setVisibility(View.VISIBLE);
                    t.setVisibility(View.GONE);
                });
            } finally {
                IN_FLIGHT.remove(host);
            }
        });
    }

    // ------------------------------------------------------------------ 순수 로직 (안드로이드 없음 — JDK 테스트)

    static final class Pure {
        private Pure() {
        }

        /** 패널 최대 높이 = 화면 가용 높이의 66% (요청 62~70%) */
        static final float MAX_PANEL_FRACTION = 0.66f;

        /**
         * 폭(dp)에 따른 격자 열 수 — 폰 세로는 4~5열, 넓은 화면(600dp 이상, 폴드 펼침)은 6~8열.
         * 360dp 미만(폴드 커버 등)은 4열, 360~599는 5열.
         */
        static int columns(int widthDp) {
            if (widthDp >= 600) {
                if (widthDp >= 960) return 8;
                if (widthDp >= 780) return 7;
                return 6;
            }
            return widthDp >= 360 ? 5 : 4;
        }

        /** 검색어가 이름·주소·호스트와 맞는지 (대소문자 무시, 앞뒤 공백 무시) */
        static boolean matches(ShortcutFolderStore.Pure.Item it, String query) {
            if (it == null) return false;
            String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
            if (q.isEmpty()) return true;
            String n = it.name == null ? "" : it.name.toLowerCase(Locale.ROOT);
            if (n.contains(q)) return true;
            String u = it.url == null ? "" : it.url.toLowerCase(Locale.ROOT);
            if (u.contains(q)) return true;
            String h = ShortcutFolderStore.Pure.host(it.url).toLowerCase(Locale.ROOT);
            return !h.isEmpty() && h.contains(q);
        }

        /**
         * 드롭다운에 보여 줄 목록.
         * - 검색어가 있으면 → 폴더 안까지 모든 바로가기 중 맞는 것만 (폴더 타일은 뺀다 — 바로가기를 찾는 것)
         * - 검색어가 없고 폴더를 보고 있으면 → 그 폴더 안의 바로가기
         * - 둘 다 아니면 → 홈 타일(홈 바로가기 + 폴더 타일)
         */
        static List<ShortcutFolderStore.Pure.Item> view(List<ShortcutFolderStore.Pure.Item> all,
                                                       String folder, String query) {
            List<ShortcutFolderStore.Pure.Item> out = new ArrayList<>();
            if (all == null) return out;
            String q = query == null ? "" : query.trim();
            if (!q.isEmpty()) {
                for (ShortcutFolderStore.Pure.Item it : all) {
                    if (!it.dir && matches(it, q)) out.add(it);
                }
                return out;
            }
            if (folder != null && !folder.isEmpty()) {
                for (ShortcutFolderStore.Pure.Item it : all) {
                    if (!it.dir && folder.equals(it.folder)) out.add(it);
                }
                return out;
            }
            for (ShortcutFolderStore.Pure.Item it : all) {
                if (it.folder.isEmpty()) out.add(it);
            }
            return out;
        }

        /**
         * 주소창 글자 → 검색어. 포커스 직후 원래 글자(baseline) 그대로면 ""(전체 보기 — URL 전체 선택 상태),
         * 글자가 바뀌면 그 글자로 필터.
         */
        static String queryFor(String baseline, String current) {
            String b = baseline == null ? "" : baseline;
            String c = current == null ? "" : current;
            if (c.equals(b)) return "";
            return c.trim();
        }

        /** 패널(격자 포함) 최대 높이 — 가용 높이의 66% */
        static int maxPanelHeight(int availableHeightPx) {
            if (availableHeightPx <= 0) return 0;
            return (int) (availableHeightPx * MAX_PANEL_FRACTION);
        }

        /**
         * 격자에 필요한 높이(px): 줄 수 × 칸 높이 + 줄 사이 간격(rows-1개) + 격자 위아래 패딩(2×padPx).
         * 2.0.83: GridView의 상하 패딩을 빠뜨려 마지막 줄 아래가 잘리던 것 — 이제 padPx로 함께 센다.
         * maxPx 를 넘으면 maxPx(그 안에서 스크롤). 항목이 0개면 0.
         */
        static int gridHeight(int count, int cols, int rowHeightPx, int spacingPx, int padPx, int maxPx) {
            if (count <= 0) return 0;
            int c = Math.max(1, cols);
            int rows = (count + c - 1) / c;
            long h = (long) rows * rowHeightPx + (long) Math.max(0, rows - 1) * spacingPx
                    + (long) Math.max(0, padPx) * 2;
            return (int) Math.min(h, Math.max(0, maxPx));
        }

        /** 머리 제목 — 편집 중에는 "즐겨찾기 편집", 폴더 안이면 "폴더명 · 편집" (2.0.83) */
        static String titleText(boolean filtering, boolean inFolder, String folder, boolean editMode) {
            if (filtering) return "검색 결과";
            if (inFolder) return editMode ? folder + " · 편집" : folder;
            return editMode ? "즐겨찾기 편집" : "즐겨찾기";
        }

        /** 편집 버튼 글자 — 평소 "편집", 편집 중 "완료" (2.0.83) */
        static String editLabel(boolean editMode) {
            return editMode ? "완료" : "편집";
        }
    }
}
