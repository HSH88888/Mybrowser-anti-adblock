package com.hsh.mybrowser;

import android.app.Dialog;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 바로가기 + 폴더 화면 (별 버튼, 1.0.90부터 **화면 가운데 둥근 폴더 팝업 카드**).
 * 저장·조회는 ShortcutFolderStore, 이 파일은 화면만. MainActivity에는 별 버튼을 붙이는 줄 하나만.
 *
 * <p>1.0.90 (갤럭시·삼성 홈 폴더 스타일):
 * <ul>
 * <li>아래에서 올라오는 세로 목록 시트 → 화면 가운데 뜨는 둥근 카드(모서리 26dp, 폭 화면폭−32dp·최대 360dp, 배경 딤)</li>
 * <li>머리: 폴더 이름(누르면 이름 수정) + `+ 추가` · `🎤 말로 추가` · `⋮ 관리` · `✕ 닫기` 아이콘 버튼</li>
 * <li>본문: 홈과 같은 둥근 아이콘의 **3열 격자** — 누르면 열기, 길게 누르면 ⋮ 메뉴(이름·순서·홈으로 꺼내기·삭제)</li>
 * <li>폴더가 여러 개면 머리 아래 칩(전체·홈·폴더들·+ 폴더)으로 바꿔 봄</li>
 * </ul>
 * 폭은 반드시 SheetUi.cardDialog()로 잡는다 — 폴드8 전면 커버(약 344dp)에서 좌우가 잘리지 않게.
 *
 * - 상단 주소창의 ☆ : 지금 페이지를 바로가기에 넣기/빼기 (넣을 곳: 마지막에 쓴 폴더, 없으면 홈)
 * - ★ 길게 누르기 : 이 카드 열기 (전체 목록 = 칩으로 골라 보기)
 * - 홈 화면의 폴더 타일을 누르면 Bridge.openShortcutFolder → showFolder()
 * - 폴더 안 사이트는 홈 ↔ 폴더로 옮길 수 있고, 폴더를 지워도 사이트는 홈으로 내려갈 뿐 지워지지 않음
 */
final class ShortcutFolderSheet implements Feature {
    final MainActivity a;
    final ShortcutFolderStore store;

    /** 폴더 팝업 카드의 최대 폭 (dp) — 폭 화면폭−32dp, 최대 360dp */
    static final float CARD_MAX_DP = 360f;

    /** '전체' 필터 표시 (폴더 이름과 겹치지 않게 쓰는 표시값) */
    static final String ALL = "\u0000all";

    private ImageButton star;
    private Dialog dialog;
    private LinearLayout card;
    private TextView titleText;
    private LinearLayout chipsBox;
    private LinearLayout body;
    private LinearLayout footer;
    private ScrollView scroll;
    private String filter = "";   // "" = 홈, ALL = 전체, 그 밖 = 폴더 이름

    ShortcutFolderSheet(MainActivity a) {
        this.a = a;
        this.store = new ShortcutFolderStore(a);
    }

    // ------------------------------------------------------------------ 별 버튼

    /** 상단 주소창 안에 붙는 ☆ 버튼 (40×44) */
    View buildStarButton() {
        star = new ImageButton(a);
        star.setImageResource(R.drawable.ic_star);
        star.setScaleType(ImageView.ScaleType.CENTER);
        star.setContentDescription("바로가기 추가");
        TypedValue tv = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        star.setBackgroundResource(tv.resourceId);
        star.setOnClickListener(v -> toggleCurrent());
        star.setOnLongClickListener(v -> {
            show();
            return true;
        });
        refreshStar();
        return star;
    }

    /** 지금 페이지를 폴더(마지막에 쓴 곳) 또는 홈에 넣기/빼기 */
    void toggleCurrent() {
        String url = a.currentUrl;
        if (url == null || url.isEmpty() || MainActivity.isHome(url)) {
            a.toast("사이트를 연 뒤에 별을 눌러 주세요");
            return;
        }
        String folder = Prefs.shortcutFolder(a.prefs);          // 마지막에 고른 폴더
        folder = ShortcutFolderStore.Pure.folderOrHome(store.all(), folder);
        boolean added = store.toggle(a.web.getTitle(), url, folder);
        if (added) {
            a.prefs.edit().putString(Prefs.SHORTCUT_STAR_FOLDER, folder).apply();
            a.toast(folder.isEmpty() ? "홈 바로가기에 추가했어요" : "'" + folder + "' 폴더에 추가했어요");
        } else {
            a.toast("바로가기에서 뺐어요");
        }
        refreshStar();
    }

    /** ☆ 보이기 — 홈과 주소창을 누른 동안에는 숨김 (BrowserBars.applyBarMode가 부름) */
    void refreshStar() {
        if (star == null) return;
        String url = a.currentUrl;
        boolean home = url == null || url.isEmpty() || MainActivity.isHome(url);
        star.setVisibility(home || a.urlBar.hasFocus() ? View.GONE : View.VISIBLE);
        boolean saved = !home && store.isSaved(url);
        star.setImageResource(saved ? R.drawable.ic_star_on : R.drawable.ic_star);
        // 저장됨 = 강조색 (화이트·다크 두 테마 모두에서 잘 보이는 파랑 — a.accent())
        star.setColorFilter(saved ? a.accent() : a.color(R.color.on_surface_variant));
        star.setContentDescription(saved ? "바로가기에서 빼기" : "바로가기 추가");
    }

    // ------------------------------------------------------------------ 카드

    void show() {
        filter = "";
        open();
    }

    /** 홈의 폴더 타일에서 열 때 — 그 폴더를 골라 보여 줌 */
    void showFolder(String folder) {
        filter = store.folders().contains(folder) ? folder : "";
        open();
    }

    boolean isOpen() {
        return dialog != null && dialog.isShowing();
    }

    void hide() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
    }

    private void open() {
        if (isOpen()) {
            render();
            return;
        }
        card = SheetUi.card(a, 26);
        card.addView(header());
        chipsBox = new LinearLayout(a);
        chipsBox.setOrientation(LinearLayout.VERTICAL);
        card.addView(chipsBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll = new ScrollView(a);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        footer = new LinearLayout(a);
        footer.setOrientation(LinearLayout.VERTICAL);
        card.addView(footer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Dialog d = SheetUi.cardDialog(a, card, CARD_MAX_DP);
        d.setOnDismissListener(x -> dialog = null);
        dialog = d;
        render();
        d.show();
        SheetUi.capCard(a, card, scroll);
    }

    /**
     * 머리 줄 — 폴더 이름(누르면 이름 수정) + `+ 추가` · `🎤 말로 추가` · `⋮ 관리` · `✕`.
     * 아이콘 버튼은 36dp로 두고 이름은 남는 폭을 다 쓴다 (좁은 커버 화면에서도 버튼이 잘리지 않게).
     */
    private LinearLayout header() {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        titleText = SheetUi.heading(a, "바로가기", 18);
        row.addView(titleText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(iconButton(R.drawable.ic_plus, "이 폴더에 추가", v -> askAddSite()));
        row.addView(iconButton(R.drawable.ic_mic, "말로 추가", v -> voiceAdd()));
        row.addView(iconButton(R.drawable.ic_menu, "폴더 관리", v -> folderMenu()));
        row.addView(iconButton(R.drawable.ic_close, "닫기", v -> hide()));
        return row;
    }

    /** 머리의 작은 아이콘 버튼 (36dp) */
    private ImageButton iconButton(int res, String label, View.OnClickListener click) {
        ImageButton b = new ImageButton(a);
        b.setImageResource(res);
        b.setColorFilter(a.color(R.color.on_surface_variant));
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setContentDescription(label);
        TypedValue tv = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        b.setBackgroundResource(tv.resourceId);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(a.dp(36), a.dp(36));
        lp.leftMargin = a.dp(2);
        b.setLayoutParams(lp);
        return b;
    }

    /** 목록·폴더 칩·아래 버튼을 지금 저장된 값으로 다시 그림 */
    void render() {
        if (body == null || titleText == null) return;
        boolean inFolder = !filter.isEmpty() && !filter.equals(ALL);
        titleText.setText(inFolder ? filter : filter.equals(ALL) ? "전체" : "홈 바로가기");
        titleText.setContentDescription(inFolder ? "폴더 이름 고치기" : "바로가기");
        titleText.setOnClickListener(inFolder ? v -> askFolderName(filter) : null);
        titleText.setClickable(inFolder);

        chipsBox.removeAllViews();
        chipsBox.addView(chips());

        body.removeAllViews();
        List<ShortcutFolderStore.Pure.Item> items;
        if (filter.equals(ALL)) items = store.all();
        else if (filter.isEmpty()) items = store.top();
        else items = store.inFolder(filter);

        if (inFolder) body.addView(folderManageRow(), rowParams(0, 6));
        if (items.isEmpty()) {
            body.addView(emptyText());
        } else {
            grid(items);
        }
        renderFooter();
        SheetUi.capCard(a, card, scroll);   // 항목이 많거나 적어지면 높이를 다시 (폴드에서도)
    }

    private LinearLayout.LayoutParams rowParams(int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = a.dp(top);
        lp.bottomMargin = a.dp(bottom);
        return lp;
    }

    /** 필터 칩 (전체 · 홈 · 폴더들 · + 폴더) — 폴더가 여러 개면 여기서 바꿔 봄 */
    private View chips() {
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, a.dp(12), 0, a.dp(2));
        row.addView(chip("전체", filter.equals(ALL), () -> {
            filter = ALL;
            render();
        }));
        row.addView(chip("홈", filter.isEmpty(), () -> {
            filter = "";
            render();
        }));
        for (String f : store.folders()) {
            row.addView(chip(f, filter.equals(f), () -> {
                filter = f;
                render();
            }));
        }
        row.addView(chipAddFolder());
        hs.addView(row, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return hs;
    }

    private TextView chip(String text, boolean on, Runnable click) {
        TextView c = new TextView(a);
        c.setText(text);
        c.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        c.setGravity(Gravity.CENTER);
        c.setSingleLine(true);
        c.setEllipsize(TextUtils.TruncateAt.END);
        c.setMaxWidth(a.dp(160));
        c.setPadding(a.dp(13), a.dp(7), a.dp(13), a.dp(7));
        c.setBackground(SheetUi.round(a, on ? a.color(R.color.accent_soft) : a.color(R.color.surface_variant), 14));
        c.setTextColor(on ? a.accent() : a.color(R.color.on_surface_variant));
        c.setTypeface(c.getTypeface(), on ? Typeface.BOLD : Typeface.NORMAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, a.dp(34));
        lp.rightMargin = a.dp(7);
        c.setLayoutParams(lp);
        c.setOnClickListener(v -> click.run());
        return c;
    }

    private TextView chipAddFolder() {
        TextView c = new TextView(a);
        c.setText("+ 폴더");
        c.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        c.setGravity(Gravity.CENTER);
        c.setPadding(a.dp(13), a.dp(7), a.dp(13), a.dp(7));
        c.setTextColor(a.color(R.color.on_surface_variant));
        c.setBackground(SheetUi.round(a, a.color(R.color.surface_variant), 14));
        c.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, a.dp(34)));
        c.setOnClickListener(v -> askFolderName(null));
        return c;
    }

    // ------------------------------------------------------------------ 3열 아이콘 격자 (1.0.90)

    /** 항목을 3열로 — 홈 화면과 같은 둥근 아이콘 + 이름 */
    private void grid(List<ShortcutFolderStore.Pure.Item> items) {
        LinearLayout row = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                body.addView(row, rowParams(i == 0 ? 8 : 2, 2));
            }
            row.addView(cell(items.get(i)), cellParams());
        }
        // 마지막 줄의 빈 칸을 채워 칸 폭을 같게 (왼쪽부터 채움)
        if (row != null) {
            for (int i = items.size() % 3; i > 0 && i < 3; i++) row.addView(new View(a), cellParams());
        }
    }

    private LinearLayout.LayoutParams cellParams() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    /** 한 칸: 둥근 아이콘(파비콘·첫 글자 또는 폴더) + 이름. 누르면 열기, 길게 누르면 메뉴. */
    private View cell(ShortcutFolderStore.Pure.Item it) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(a.dp(2), a.dp(6), a.dp(2), a.dp(6));
        TypedValue tv = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        c.setBackgroundResource(tv.resourceId);

        FrameLayout icon;
        if (it.dir) {
            icon = new FrameLayout(a);
            icon.setBackground(SheetUi.round(a, a.color(R.color.accent_soft), 15));
            ImageView ic = new ImageView(a);
            ic.setImageResource(R.drawable.ic_folder);
            ic.setColorFilter(a.accent());
            ic.setScaleType(ImageView.ScaleType.CENTER);
            float s = a.dp(26);
            icon.addView(ic, new FrameLayout.LayoutParams((int) s, (int) s, Gravity.CENTER));
        } else {
            icon = SheetUi.badge(a, 52, it.name, it.url);
        }
        c.addView(icon, new LinearLayout.LayoutParams(a.dp(52), a.dp(52)));

        TextView name = new TextView(a);
        name.setText(it.name);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        name.setTextColor(a.color(R.color.on_surface));
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setMaxWidth(a.dp(88));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = a.dp(6);
        c.addView(name, nlp);

        c.setOnClickListener(v -> {
            if (it.dir) {
                filter = it.name;
                render();
            } else {
                open(it.url);
            }
        });
        c.setOnLongClickListener(v -> {
            if (it.dir) folderMenuFor(it.name);
            else rowMenu(it);
            return true;
        });
        return c;
    }

    private View folderManageRow() {
        LinearLayout r = SheetUi.cardRow(a, "폴더 관리", "이름 바꾸기 · 폴더 삭제", v -> folderMenu());
        r.setPadding(a.dp(8), a.dp(2), a.dp(8), a.dp(2));
        return r;
    }

    private View emptyText() {
        TextView t = new TextView(a);
        t.setText(filter.isEmpty()
                ? "아직 바로가기가 없어요.\n주소창의 ☆을 눌러 이 페이지를 담아 보세요."
                : "이 폴더에는 아직 사이트가 없어요.\n위의 + 를 누르거나 ☆을 눌러 담아 보세요.");
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setTextColor(a.color(R.color.on_surface_variant));
        t.setLineSpacing(a.dp(4), 1f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(a.dp(12), a.dp(26), a.dp(12), a.dp(22));
        return t;
    }

    /** 카드 맨 아래: 지금 페이지를 이 목록에 넣기/빼기 */
    private void renderFooter() {
        footer.removeAllViews();
        String url = a.currentUrl;
        if (url == null || url.isEmpty() || MainActivity.isHome(url)) return;
        String folder = filter.equals(ALL) ? "" : filter;
        boolean saved = store.isSaved(url);
        String where = folder.isEmpty() ? "홈" : "'" + folder + "' 폴더";
        String label = saved ? "이 페이지 바로가기 빼기" : where + "에 이 페이지 담기";
        LinearLayout r = SheetUi.cardRow(a, label,
                saved ? ShortcutFolderStore.Pure.host(url) : null, v -> {
                    boolean added = store.toggle(a.web.getTitle(), url, folder);
                    if (added) a.prefs.edit().putString(Prefs.SHORTCUT_STAR_FOLDER, folder).apply();
                    a.toast(added ? (folder.isEmpty() ? "홈 바로가기에 추가했어요" : "'" + folder + "' 폴더에 추가했어요")
                            : "바로가기에서 뺐어요");
                    refreshStar();
                    render();
                });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = a.dp(8);
        footer.addView(SheetUi.line(a), lp);
        footer.addView(r, rowParams(2, 0));
    }

    // ------------------------------------------------------------------ 고치기

    private void open(String url) {
        hide();
        if (url != null && !url.isEmpty()) a.web.loadUrl(url);
    }

    /** 🎤 말로 추가 — 지금 고른 곳(홈 또는 폴더)에 담는다 (음성 인식은 VoiceShortcutAdd) */
    private void voiceAdd() {
        boolean all = filter.equals(ALL);
        a.voice.start(all ? "" : filter);
    }

    /** `+ 추가` — 지금 고른 폴더(또는 홈)에 사이트를 직접 넣는 둥근 카드 */
    private void askAddSite() {
        String folder = filter.equals(ALL) ? "" : filter;
        LinearLayout box = SheetUi.card(a, 24);
        box.addView(SheetUi.heading(a, folder.isEmpty() ? "홈에 추가" : "'" + folder + "'에 추가", 17));
        EditText nameIn = SheetUi.input(a, "", "이름 (예: 네이버)", 40);
        EditText urlIn = SheetUi.input(a, "", "주소 (예: naver.com)", 200);
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p1.topMargin = a.dp(14);
        box.addView(nameIn, p1);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p2.topMargin = a.dp(8);
        box.addView(urlIn, p2);
        final Dialog[] holder = new Dialog[1];
        LinearLayout btns = SheetUi.buttons(a, "취소", v -> {
            if (holder[0] != null) holder[0].dismiss();
        }, "추가", a.accent(), a.onAccent(), v -> {
            String n = nameIn.getText().toString().trim();
            String raw = urlIn.getText().toString().trim();
            if (raw.isEmpty()) {
                a.toast("주소를 입력해 주세요");
                return;
            }
            String url = VoiceShortcutAdd.Pure.fullUrl(raw);
            if (url.isEmpty()) {
                a.toast("주소가 올바르지 않아요 (예: naver.com)");
                return;
            }
            boolean ok = store.add(ShortcutFolderStore.Pure.title(n, url), url, folder);
            if (!ok) a.toast("이미 있는 주소예요");
            if (holder[0] != null) holder[0].dismiss();
            render();
        });
        LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p3.topMargin = a.dp(18);
        box.addView(btns, p3);
        Dialog d = SheetUi.cardDialog(a, box);
        holder[0] = d;
        d.show();
        nameIn.requestFocus();
    }

    private void rowMenu(ShortcutFolderStore.Pure.Item it) {
        List<String> labels = new ArrayList<>();
        List<Runnable> runs = new ArrayList<>();
        labels.add("이름 고치기");
        runs.add(() -> askRename(it));
        if (!it.folder.isEmpty()) {
            // 폴더 안: 순서 바꾸기(위/아래)·홈으로 꺼내기 (폴더 안에서만 보임)
            List<ShortcutFolderStore.Pure.Item> in = store.inFolder(it.folder);
            int at = in.indexOf(it);
            if (at > 0) {
                labels.add("위로 이동");
                runs.add(() -> {
                    store.moveInFolder(it.url, -1);
                    render();
                });
            }
            if (at >= 0 && at < in.size() - 1) {
                labels.add("아래로 이동");
                runs.add(() -> {
                    store.moveInFolder(it.url, 1);
                    render();
                });
            }
            labels.add("홈으로 꺼내기");
            runs.add(() -> askTakeOut(it));
        }
        labels.add("폴더로 옮기기");
        runs.add(() -> askMove(it));
        labels.add("삭제");
        runs.add(() -> askDelete(it));
        SheetUi.listCard(a, it.name, labels.toArray(new String[0]), i -> runs.get(i).run()).show();
    }

    /** 폴더 안 사이트를 홈(바깥)으로 꺼내기 — 지우지 않고 꺼내기만 한다 */
    private void askTakeOut(ShortcutFolderStore.Pure.Item it) {
        store.move(it.url, "");
        a.toast("'" + it.name + "'을(를) 홈으로 꺼냈어요");
        render();
    }

    private void askRename(ShortcutFolderStore.Pure.Item it) {
        SheetUi.inputCard(a, "이름 고치기", "이름", it.name, 40, "저장", n -> {
            String name = ShortcutFolderStore.Pure.title(n, it.url);
            List<ShortcutFolderStore.Pure.Item> items = store.all();
            List<ShortcutFolderStore.Pure.Item> next = new ArrayList<>();
            for (ShortcutFolderStore.Pure.Item x : items) {
                next.add(x.url.equals(it.url) && !x.dir
                        ? new ShortcutFolderStore.Pure.Item(name, x.url, x.folder, false) : x);
            }
            store.save(next);
            render();
            return true;
        }).show();
    }

    private void askMove(ShortcutFolderStore.Pure.Item it) {
        List<String> names = new ArrayList<>();
        names.add("홈 (폴더 없음)");
        names.addAll(store.folders());
        final String[] arr = names.toArray(new String[0]);
        SheetUi.listCard(a, "어디로 옮길까요?", arr, i -> {
            store.move(it.url, i == 0 ? "" : arr[i]);
            render();
        }).show();
    }

    private void askDelete(ShortcutFolderStore.Pure.Item it) {
        SheetUi.confirm(a, "바로가기 삭제", "'" + it.name + "'을(를) 바로가기에서 지울까요?",
                "삭제", true, () -> {
                    store.remove(it.url);
                    refreshStar();
                    render();
                }).show();
    }

    /** ⋮ — 지금 고른 폴더의 이름 바꾸기·삭제 (홈/전체에서는 폴더 만들기만) */
    private void folderMenu() {
        if (filter.isEmpty() || filter.equals(ALL)) {
            SheetUi.listCard(a, "폴더", new String[]{"새 폴더 만들기"}, i -> askFolderName(null)).show();
            return;
        }
        folderMenuFor(filter);
    }

    /** 지정한 폴더의 이름 바꾸기·삭제 (폴더 안 ⋮ 및 홈/전체 폴더 타일 길게 누르기 공용) */
    private void folderMenuFor(final String folder) {
        SheetUi.listCard(a, "'" + folder + "' 폴더",
                new String[]{"이름 바꾸기", "폴더 삭제 (안의 사이트는 홈으로)"}, i -> {
                    if (i == 0) askFolderName(folder);
                    else SheetUi.confirm(a, "폴더 삭제", "'" + folder + "' 폴더를 지울까요?\n안에 있던 사이트 "
                            + store.countIn(folder) + "개는 홈으로 옮겨집니다.", "삭제", true, () -> {
                        store.removeFolder(folder);
                        if (filter.equals(folder)) filter = "";
                        render();
                    }).show();
                }).show();
    }

    /** 폴더 만들기(fromName null) / 이름 바꾸기(fromName = 지금 이름) */
    private void askFolderName(final String fromName) {
        SheetUi.inputCard(a, fromName == null ? "새 폴더" : "폴더 이름 바꾸기",
                "폴더 이름 (20자까지)", fromName == null ? "" : fromName, 20,
                fromName == null ? "만들기" : "저장", n -> {
                    boolean ok = fromName == null ? store.addFolder(n) : store.renameFolder(fromName, n);
                    if (!ok) {
                        a.toast(n.isEmpty() ? "이름을 입력해 주세요"
                                : n.length() > 20 ? "이름은 20자까지예요" : "같은 이름의 폴더가 있어요");
                        return false;
                    }
                    filter = n;
                    render();
                    return true;
                }).show();
    }

    // ------------------------------------------------------------------ 알림 (Feature)

    @Override
    public void onUrlChanged(String url) {
        refreshStar();
        if (isOpen()) render();
    }

    @Override
    public void onThemeChanged() {
        refreshStar();
        if (isOpen()) render();
    }

    @Override
    public void onScreenChanged() {
        if (isOpen()) {
            SheetUi.relayout(dialog, a, CARD_MAX_DP);   // 폴드를 펴고 접으면 폭을 다시 (화면폭−32dp·최대 360dp)
            SheetUi.capCard(a, card, scroll);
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
        hide();
    }
}
