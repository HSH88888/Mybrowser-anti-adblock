package com.hsh.mybrowser;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.net.URLEncoder;

/**
 * 화면 막대 — 상단 주소 알약(세 모양)과 하단 7칸을 만들고(build), 하단 칸 부품(barItem·BarItem·barPill),
 * 주소를 옮기고(go·goAi·goHome), 막대의 보임/색을 상태에 맞춘다(applyBarMode·updateUrlBar·updateNav).
 *
 * <p>기능 도우미가 아니다 (Feature 알림을 받지 않음 — MainActivity가 직접 부름).
 * 뷰 필드(topBar·urlPill·urlBar·bottomBar …)는 다른 파일도 쓰므로 MainActivity에 있다.
 */
final class BrowserBars {

    final MainActivity a;

    /** 하단 칸들 — 폭이 바뀌면 `applyNavLayout`이 모양(글자 보임·아이콘 크기)을 다시 맞춘다 (2.0.24) */
    final java.util.List<BarItem> navItems = new java.util.ArrayList<>();

    BrowserBars(MainActivity a) {
        this.a = a;
    }

    // ------------------------------------------------------------------ 화면 구성

    /** 하단 바 아이콘 (누르는 일은 칸 전체가 맡음) */
    ImageView navIcon(int res, int tint) {
        ImageView v = new ImageView(a);
        v.setImageResource(res);
        v.setColorFilter(tint);
        v.setScaleType(ImageView.ScaleType.CENTER);
        return v;
    }

    /**
     * 하단 바 한 칸의 손잡이. 아이콘·이름을 들고 있어서 켜짐(강조색)·꺼짐(보조 회색)을 바로 바꿀 수 있다.
     * 켜지면 **옅은 강조색 알약 바탕 + 강조색 아이콘·이름**이 함께 붙는다 — 다크 테마에서도 눌린 상태가
     * 한눈에 보이게 (1.0.83: 예전에는 아이콘 색만 바뀌어서 AI·번역을 눌러도 표시가 없다는 신고를 고침).
     * (1.0.88: 하단이 7칸이 되어 읽어주기는 더보기 안으로, 켜고 끄는 칸은 AI·번역 둘만 남았다)
     */
    static final class BarItem {
        MainActivity a;
        LinearLayout view;
        ImageView icon;
        TextView label;
        /** 라벨 글자 (폭에 따라 칸마다 접을지 판단) */
        String labelText;
        int ripple = 0;

        void setTint(boolean on, int accent, int normal) {
            int c = on ? accent : normal;
            if (icon != null) icon.setColorFilter(c);
            if (label != null) label.setTextColor(c);
            if (a == null) return;
            if (on) view.setBackground(a.bars.barPill(accent));
            else if (ripple != 0) view.setBackgroundResource(ripple);
            else view.setBackground(null);
        }
    }

    /**
     * 하단 바 켜짐 바탕: 옅은 강조색 알약 + 1dp 강조색 테두리 (누르는 물결은 그대로 살림).
     * 다크 테마의 강조색은 밝은 파랑이라 이 바탕 위에서도 글자·아이콘이 잘 보인다.
     */
    Drawable barPill(int accent) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(a.color(R.color.accent_soft));
        g.setCornerRadius(a.dp(16));
        g.setStroke(Math.max(1, a.dp(1)), accent);
        Drawable inset = new InsetDrawable(g, a.dp(5), a.dp(1), a.dp(5), a.dp(1));
        ColorStateList rip = ColorStateList.valueOf((accent & 0x00FFFFFF) | 0x33000000);
        return new RippleDrawable(rip, inset, null);
    }

    /**
     * 하단 바 한 칸 (2.0.24 — 사용자 요청): **한 줄**에 [아이콘 · 글자]를 나란히 두어 상단 주소 알약(44dp)과
     * 두께를 맞춘다(예전에는 아이콘 위·글자 아래 2줄 56dp). 폭에 따라 모양이 달라진다 —
     * 넓은 화면(폴드 펼침)은 아이콘 20dp + 글자 10sp, 좁은 전면(344dp)은 칸이 좁아 **글자를 접고** 아이콘만 24dp로 둔다
     * (`TopBarFit.navWithLabel`·`navLabelFits`·`navIconDp`, `applyNavLayout`이 폭이 바뀔 때 다시 맞춤).
     * 칸 수만큼 균등하게 나눠 쓴다.
     *
     * <p><b>2.0.30 — 8칸.</b> 뒤로·앞으로·홈·마이크는 **글자를 만들지 않고**(labelShown=false) 아이콘만 남겨
     * 폭을 확보하고, 라벨이 있는 칸(이중 자막·AI·번역·더보기)은 **칸마다 글자 폭이 달라** 각자 접힌다.
     * '이중 자막'은 두 줄(`twoLine`)이라 라벨 폭이 두 글자뿐이다.
     */
    private BarItem cell(View icon, String label, boolean labelShown, boolean twoLine,
                         View.OnClickListener click) {
        BarItem b = new BarItem();
        b.a = a;
        b.labelText = label;
        LinearLayout item = new LinearLayout(a);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER);
        item.setMinimumHeight(a.dp(TopBarFit.NAV_ROW_DP));
        item.setPadding(a.dp(1), 0, a.dp(1), 0);
        TypedValue tv = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        b.ripple = tv.resourceId;
        item.setBackgroundResource(b.ripple);
        item.setContentDescription(label.replace("\n", " "));   // 라벨을 접어도 접근성은 글자로 읽어 준다
        int iconPx = a.dp(TopBarFit.NAV_ICON_WIDE_DP);
        if (icon != null) {
            item.addView(icon, new LinearLayout.LayoutParams(iconPx, iconPx));
            b.icon = icon instanceof ImageView ? (ImageView) icon : null;
        }
        if (labelShown) {
            TextView t = new TextView(a);
            t.setText(label);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            t.setGravity(Gravity.CENTER);
            t.setTextColor(a.color(R.color.on_surface_variant));
            if (twoLine) {
                // '이중 자막' — 두 줄로 써서 가로 폭을 아낀다 ('이중' 위, '자막' 아래, 가운데 정렬, 2.0.30)
                t.setMaxLines(2);
                t.setSingleLine(false);
                t.setLineSpacing(0, 0.95f);
            } else {
                t.setSingleLine(true);
            }
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.leftMargin = a.dp(TopBarFit.NAV_GAP_DP);
            item.addView(t, tlp);
            a.navLabels.add(t);
            b.label = t;
        }
        item.setOnClickListener(click);
        b.view = item;
        navItems.add(b);
        return b;
    }

    /** 하단 칸 하나 — [아이콘 · 글자]. labelShown=false면 글자를 만들지 않아 아이콘만 남는다 (2.0.30) */
    BarItem barItem(View icon, String label, boolean labelShown, View.OnClickListener click) {
        return cell(icon, label, labelShown, false, click);
    }

    /**
     * 하단 칸 하나 — 자막(CC) 아이콘 + **두 줄** 라벨 ('이중' / '자막', 2.0.30 — 사용자 지시
     * "이중자막을 2줄로 써서 공간을 확보하고 지금 이중자막 왼쪽에 있는건 아이콘으로").
     * 두 줄이라 라벨 폭이 두 글자뿐 = 칸 하나가 크게 남는다.
     */
    BarItem twoLineItem(int iconRes, String label, View.OnClickListener click) {
        return cell(navIcon(iconRes, a.color(R.color.on_surface_variant)), label, true, true, click);
    }

    /**
     * 폭에 맞춰 하단 칸 모양을 다시 맞춘다 (2.0.24) — 폴드 펴기·접기·회전에서 `bottomBar`의 폭이 바뀌면 불린다.
     * 넓은 화면(≥ `TopBarFit.NAV_WIDE_DP`)은 [아이콘 글자] 한 줄, 좁은 전면은 글자를 접어 잘리지 않게 한다.
     * 두 경우 모두 한 줄 두께는 `TopBarFit.NAV_ROW_DP`(44dp) — 상단 주소 알약과 같다.
     * 2.0.30: 라벨을 가진 칸은 **칸마다** 자기 글자 폭으로 판단한다 — '더보기'(3글자)는 넓은 화면에서
     * 늘 보이고, 두 줄 라벨 '이중/자막'(두 글자)은 그보다 좁은 화면(520dp)에서도 들어간다.
     */
    void applyNavLayout(int widthPx) {
        if (widthPx <= 0) return;
        int widthDp = Math.round(widthPx / a.getResources().getDisplayMetrics().density);
        boolean withLabel = TopBarFit.navWithLabel(widthDp);
        int iconPx = a.dp(TopBarFit.navIconDp(withLabel));
        for (BarItem b : navItems) {
            if (b == null || b.view == null) continue;
            boolean show = withLabel && b.label != null && TopBarFit.navLabelFits(widthDp, b.labelText);
            if (b.label != null) b.label.setVisibility(show ? View.VISIBLE : View.GONE);
            if (b.icon != null) {
                ViewGroup.LayoutParams lp = b.icon.getLayoutParams();
                if (lp != null && (lp.width != iconPx || lp.height != iconPx)) {
                    lp.width = iconPx;
                    lp.height = iconPx;
                    b.icon.setLayoutParams(lp);
                }
            }
            b.view.setMinimumHeight(a.dp(TopBarFit.NAV_ROW_DP));
            if (b.view.getPaddingLeft() != a.dp(1) || b.view.getPaddingTop() != 0) {
                b.view.setPadding(a.dp(1), 0, a.dp(1), 0);
            }
        }
    }

    /** 하단 바 한 칸 (그림 파일로, 글자 있음) */
    BarItem barItem(int iconRes, String label, View.OnClickListener click) {
        return cell(navIcon(iconRes, a.color(R.color.on_surface_variant)), label, true, false, click);
    }

    /** 하단 바 한 칸 (그림 파일로) — labelShown=false면 아이콘만 (2.0.30) */
    BarItem barItem(int iconRes, String label, boolean labelShown, View.OnClickListener click) {
        return cell(navIcon(iconRes, a.color(R.color.on_surface_variant)), label, labelShown, false, click);
    }

    /** 하단 칸 하나 — [아이콘 · 글자] (AI·번역이 쓴다) */
    BarItem barItem(View icon, String label, View.OnClickListener click) {
        return cell(icon, label, true, false, click);
    }

    /** 칸 하나를 만들어 화면에 넣을 View로 돌려준다 — 글자 없는 칸(뒤로·앞으로·홈·마이크)은 labelShown=false (2.0.30) */
    LinearLayout bottomItem(View icon, String label, boolean labelShown, View.OnClickListener click) {
        return barItem(icon, label, labelShown, click).view;
    }

    void build() {
        FrameLayout root = new FrameLayout(a) {
            /** 2.0.64: 숨은 제어창 자리를 누른 손가락 — 떼는 순간 제어창을 보이게만 한다 (그 손가락은 버튼에 가지 않음) */
            private boolean revealOnUp = false;

            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                // 1.0.117: 제어창은 영상 화면의 **위쪽 160dp·가로 18~78%**(1.0.123)를 눌렀을 때만 띄운다 (판단은 VideoControls.Pure 한 곳).
                // 진입할 때는 저절로 뜨지 않으므로 이 길이 제어창의 유일한 입구다 — 뜨면 3초 뒤 스스로 사라진다.
                // 가로 18~78%만 받는 이유: 유톺부 왼쪽 `YouTube` 로고·오른쪽 검색 아이콘을 누를 때 제어창이 끼어들지 않게.
                // 2.0.64 (예약 2번, 사용자 요청): 예전에는 누르는 순간(DOWN) 제어창을 보이게 한 뒤 같은 손가락을 내려보내서,
                // 안 보이던 `나가기 ✕`·`−10초` 자리를 누르면 그 버튼이 바로 실행됐다. 이제 숨어 있었으면 **떼는 순간 보이게만**
                // 하고(그 손가락은 이미 영상·페이지로 감), 보이는 동안 누를 때만 버튼이 실행된다.
                int act = ev.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    revealOnUp = false;
                    if (a.video.touchShowsControls(ev.getX(), ev.getY(), getWidth())) {
                        if (a.video.controlsShown()) a.video.showControls();   // 보이는 중 — 3초를 다시 세고 손가락은 버튼으로
                        else revealOnUp = true;                                 // 숨은 중 — 떼면 보이게만
                    }
                } else if (act == MotionEvent.ACTION_UP && revealOnUp) {
                    revealOnUp = false;
                    a.video.showControls();
                } else if (act == MotionEvent.ACTION_CANCEL) {
                    revealOnUp = false;
                }
                // 2.0.58: 화면 잠금 중이면 열쇠에서 시작한 손가락만 내려보낸다 — 영상·페이지·막대·가장자리 스와이프 모두 막힘
                if (a.video.lockConsumes(ev)) return true;
                return super.dispatchTouchEvent(ev);
            }
        };
        LinearLayout main = new LinearLayout(a);
        main.setOrientation(LinearLayout.VERTICAL);
        a.rootView = root;
        a.mainView = main;
        root.addView(main, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 상단: [N] 창 목록 + [☆ · 주소창 · ☆ · ↻ · ⇊ · ⛶ · →] 알약 + (쇼츠 칩) + 🌙
        //   2.0.25 — 방패(광고 차단)를 빼고 ⇊·⛶를 알약 안 ⟳ 오른쪽으로 옮겼다 (사용자 시안).
        //   광고 차단은 `더보기 › 광고 차단`에 그대로 있고, 그 34dp가 주소창 몫이 된다 (TopBarFit).
        //   아이콘 칸 폭은 TopBarFit(dp 상수 한 곳)에서 온다 — 폭 계산은 tests/TopBarFitCheck.java가 확인 (1.0.99)
        a.topBar = new LinearLayout(a);
        a.topBar.setOrientation(LinearLayout.HORIZONTAL);
        a.topBar.setGravity(Gravity.CENTER_VERTICAL);
        a.topBar.setPadding(a.dp(TopBarFit.PAD_LEFT_DP), a.dp(6), a.dp(TopBarFit.PAD_RIGHT_DP), a.dp(6));

        a.urlPill = new LinearLayout(a);
        a.urlPill.setOrientation(LinearLayout.HORIZONTAL);
        a.urlPill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(a.color(R.color.surface_variant));
        pillBg.setCornerRadius(a.dp(22));
        a.urlPill.setBackground(pillBg);

        // 돋보기 — 홈의 미니 알약, 그리고 주소창을 눌렀을 때(웹페이지 포함) 알약 왼쪽 끝
        a.searchIcon = new ImageView(a);
        a.searchIcon.setImageResource(R.drawable.ic_search);
        a.searchIcon.setScaleType(ImageView.ScaleType.CENTER);
        a.searchIcon.setContentDescription("검색 또는 주소 입력");
        a.searchIcon.setVisibility(View.GONE);
        a.urlPill.addView(a.searchIcon, new LinearLayout.LayoutParams(a.dp(36), a.dp(44)));

        // 방패(광고 차단)는 2.0.25에 상단 바에서 **뺐다** — `더보기 › 광고 차단`(BrowserMenu.M_ADBLOCK)과
        // 홈의 광고 차단 줄(Bridge)이 그대로 맡는다. 주소 알약 왼쪽은 누를 때·홈에서만 돋보기가 놓인다.

        a.urlBar = new EditText(a);
        a.urlBar.setSingleLine(true);
        a.urlBar.setHint("검색 또는 주소 입력");
        a.urlBar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        a.urlBar.setTextColor(a.color(R.color.on_surface));
        a.urlBar.setHintTextColor(a.color(R.color.on_surface_variant));
        a.urlBar.setImeOptions(EditorInfo.IME_ACTION_GO);
        a.urlBar.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        a.urlBar.setSelectAllOnFocus(true);
        a.urlBar.setPadding(a.dp(6), a.dp(10), a.dp(6), a.dp(10));
        a.urlBar.setBackground(null);   // 알약 바탕을 그대로 씀
        // 1.0.99: 폴드 전면 커버(약 344dp)처럼 좁은 폭에서도 주소창이 0까지 줄어들어
        // 오른쪽 ⛶ 버튼을 화면 밖으로 밀어내지 않게 (EditText의 기본 최소 폭을 없앤다)
        a.urlBar.setMinWidth(0);
        a.urlBar.setOnEditorActionListener((v, actionId, ev) -> {
            boolean enter = ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && ev.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_GO || enter) {
                go(a.urlBar.getText().toString());
                return true;
            }
            return false;
        });
        a.urlPill.addView(a.urlBar, new LinearLayout.LayoutParams(0, a.dp(44), 1f));

        // 2.0.67: 인스타그램 설정 버튼 — 인스타그램을 볼 때만 ☆ 왼쪽에 (IgLayout.updateTopButton)
        a.urlPill.addView(a.igLayout.buildTopButton(), new LinearLayout.LayoutParams(a.dp(TopBarFit.IG_DP), a.dp(44)));

        // ☆ 지금 페이지를 바로가기(폴더)에 넣기/빼기 — 길게 누르면 목록 (ShortcutFolderSheet)
        a.starBtn = a.shortcuts.buildStarButton();
        a.urlPill.addView(a.starBtn, new LinearLayout.LayoutParams(a.dp(TopBarFit.STAR_DP), a.dp(44)));

        a.reloadBtn = a.iconButton(R.drawable.ic_reload, a.color(R.color.on_surface_variant), v -> {
            if (a.web.getProgress() < 100) {
                a.web.stopLoading();
            } else {
                a.web.reload();
            }
        });
        a.reloadBtn.setContentDescription("새로고침");
        a.urlPill.addView(a.reloadBtn, new LinearLayout.LayoutParams(a.dp(TopBarFit.RELOAD_DP), a.dp(44)));

        // ⇊ 자동 스크롤 — 2.0.25: 알약 안 ⟳ 오른쪽 (사용자 시안 `[탭 · 주소 … · ☆ · ↻ · ⇊ · ⛶ · →] · 🌙`)
        //   1탭 켜기/끄기, 길게 = 속도 (홈에서는 숨김 — AutoScroll.updateButton)
        a.urlPill.addView(a.autoScroll.buildTopButton(),
                new LinearLayout.LayoutParams(a.dp(TopBarFit.AUTO_DP), a.dp(44)));

        // ⛶ 전체 페이지 — 알약 안 → 왼쪽. 1.0.99: 전체 페이지 중에도 이 버튼이 그대로 보이고,
        // 누르면 **나간다** (toggleVideoMode — 상단 주소창으로 바로 해제)
        a.fsFab = a.iconButton(R.drawable.ic_fullscreen, a.color(R.color.on_surface_variant), v -> a.video.toggleVideoMode());
        a.fsFab.setContentDescription("전체화면으로 보기");
        a.fsFab.setVisibility(View.GONE);
        a.urlPill.addView(a.fsFab, new LinearLayout.LayoutParams(a.dp(TopBarFit.FS_DP), a.dp(44)));

        // ✦ AI 칩 — 주소창을 눌렀을 때만 입력칸 오른쪽에 (누르면 입력한 말로 AI 검색, 빈 채면 AI 검색 첫 화면)
        a.aiChip = new LinearLayout(a);
        a.aiChip.setOrientation(LinearLayout.HORIZONTAL);
        a.aiChip.setGravity(Gravity.CENTER);
        a.aiChip.setPadding(a.dp(10), 0, a.dp(11), 0);
        a.aiChip.setContentDescription("AI에게 물어보기");
        a.aiChip.setOnClickListener(v -> goAi(a.urlBar.getText().toString()));
        a.aiChipIcon = new ImageView(a);
        a.aiChipIcon.setImageResource(R.drawable.ic_ai);
        a.aiChipIcon.setScaleType(ImageView.ScaleType.CENTER);
        a.aiChip.addView(a.aiChipIcon, new LinearLayout.LayoutParams(a.dp(15), a.dp(15)));
        a.aiChipText = new TextView(a);
        a.aiChipText.setText("AI");
        a.aiChipText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        a.aiChipText.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams atl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        atl.leftMargin = a.dp(4);
        a.aiChip.addView(a.aiChipText, atl);
        a.aiChip.setVisibility(View.GONE);
        LinearLayout.LayoutParams acl = new LinearLayout.LayoutParams(a.dp(64), a.dp(32));
        acl.rightMargin = a.dp(6);
        a.urlPill.addView(a.aiChip, acl);

        // → 입력한 주소로 이동 (강조색 동그라미, 글자가 있을 때만 진해짐) · 길게 누르면 AI에게 물어보기
        // 주소창을 누른 채로 빈 입력에서 누르면 접기만 함
        a.goBox = a.circleButton(R.drawable.ic_go, a.accent(), a.onAccent(), v -> {
            String t = a.urlBar.getText().toString().trim();
            if (t.isEmpty()) {
                a.urlBar.clearFocus();
                hideKeyboard();
                return;
            }
            go(t);
        });
        a.goBox.setContentDescription("입력한 주소로 이동");
        a.goBox.setOnLongClickListener(v -> {
            goAi(a.urlBar.getText().toString());
            return true;
        });
        a.urlPill.addView(a.goBox, new LinearLayout.LayoutParams(a.dp(TopBarFit.GO_DP), a.dp(44)));
        a.urlPill.setPadding(0, 0, a.dp(TopBarFit.PILL_PAD_RIGHT_DP), 0);
        // 알약의 빈 곳(돋보기 등)을 눌러도 입력창에 커서가 가게 (누르면 전체 폭으로 펌)
        a.urlPill.setOnClickListener(v -> a.urlBar.requestFocus());
        a.searchIcon.setOnClickListener(v -> a.urlBar.requestFocus());

        a.urlBar.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int a2) {
            }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) {
                updateGo();
                // 2.0.82: 주소창 즐겨찾기 드롭다운 — 입력에 맞춰 실시간 필터 (AddressShortcutDrop)
                a.shortcutDrop.onAddressTextChanged(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        a.urlBar.setOnFocusChangeListener((v, hasFocus) -> {
            // 누르면 주변 버튼을 접고 알약을 전체 폭으로 펼친다 (applyBarMode)
            a.yt.updateShortsButtons();
            // 2.0.82: 주소창을 누르면 바로 아래에 즐겨찾기 드롭다운 (AddressShortcutDrop)
            a.shortcutDrop.onAddressFocus(hasFocus);
            updateGo();
            applyBarMode();
        });

        a.topBar.addView(a.tabs.buildTopButton(), new LinearLayout.LayoutParams(a.dp(TopBarFit.TABS_DP), a.dp(44)));
        a.topBar.addView(a.urlPill, new LinearLayout.LayoutParams(0, a.dp(44), 1f));

        // 유튜브 쇼츠에서만 나타나는 '반복 / 자동' 칩 (YouTubeTools)
        LinearLayout.LayoutParams snl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, a.dp(36));
        snl.leftMargin = a.dp(6);
        a.topBar.addView(a.yt.buildTopButton(), snl);

        // 🌙 웹페이지 다크 모드 (1.0.106) — 알약 밖 오른쪽 끝. 누를 때마다 켜기/끄기, 홈·주소창 누를 때는 숨김
        //   (WebDarkMode.updateButton — 켜짐이면 강조색, 꺼짐이면 보조 회색)
        a.topBar.addView(a.webDark.buildTopButton(), new LinearLayout.LayoutParams(a.dp(TopBarFit.WEB_DARK_DP), a.dp(44)));
        main.addView(a.topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 진행 막대: 바탕은 연회색, 채움만 강조색 (예전에는 둘 다 테마 색이라 안 보였음)
        a.progress = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        a.progress.setMax(100);
        a.progress.setIndeterminate(false);
        a.progress.setVisibility(View.INVISIBLE);
        main.addView(a.progress, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(2)));

        // 웹 화면
        FrameLayout content = new FrameLayout(a);
        a.web = a.webView.newWebView();
        content.addView(a.web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        main.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        // AI 해석 창 (번역 모드에서 문장을 누르면 웹페이지 아래에 열림)
        a.translator.buildPanel(main, main.indexOfChild(content) + 1);

        // 하단 구분선
        a.divider = new View(a);
        a.divider.setBackgroundColor(a.color(R.color.outline));
        main.addView(a.divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        // 하단 8칸 (2.0.30 — 사용자 지시 "뒤. 뒤. 앞으로 이중 자막. 홈 버튼, 마이크, AI 번역 더보기"):
        //   뒤로 · 앞으로 · 이중 자막 · 홈 · 마이크 · AI · 번역 · 더보기 (균등 8칸)
        //   뒤로·앞으로·홈·마이크는 **글자 없이 아이콘만**(위치가 익숙해 글자가 필요 없다 — 폭도 그만큼 남는다),
        //   이중 자막 = `ExtensionHub`가 만드는 켜기/끄기 칸(자막 아이콘 + 두 줄 '이중/자막'),
        //   마이크 = 말로 이동·명령(VoiceCommand), 더보기는 우측 하단에 뜨는 크롬식 팝업 카드(BrowserMenu)
        a.bottomBar = new LinearLayout(a);
        a.bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        a.bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        a.bottomBar.setBackgroundColor(a.color(R.color.surface));

        int icon = a.color(R.color.on_surface_variant);
        a.backBtn = navIcon(R.drawable.ic_back, icon);
        a.fwdBtn = navIcon(R.drawable.ic_forward, icon);
        a.homeBtn = navIcon(R.drawable.ic_home, icon);
        a.moreBtn = navIcon(R.drawable.ic_menu, icon);
        a.backItem = bottomItem(a.backBtn, "뒤로", false, v -> {
            if (a.web.canGoBack()) a.web.goBack();
        });
        a.fwdItem = bottomItem(a.fwdBtn, "앞으로", false, v -> {
            if (a.web.canGoForward()) a.web.goForward();
        });
        View subItem = a.extensions.buildBottomItem();   // '이중 자막' — 누르면 켜기/끄기 (2.0.30)
        View homeItem = bottomItem(a.homeBtn, "홈", false, v -> goHome());
        homeItem.setOnLongClickListener(v -> {
            a.tabs.show();
            return true;
        });
        View moreItem = bottomItem(a.moreBtn, "더보기", true, v -> a.menu.showMenu(v));

        View[] items = {a.backItem, a.fwdItem, subItem, homeItem, a.voiceCmd.buildBottomItem(),
                a.aiAsk.buildBottomItem(), a.translator.buildBottomItem(), moreItem};
        for (View it : items) {
            a.bottomBar.addView(it, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        main.addView(a.bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // 2.0.24: 폴드를 펴거나 접어 폭이 바뀌면 하단 칸 모양을 다시 맞춘다 (넓으면 [아이콘 글자], 좁으면 글자를 접는다)
        a.bottomBar.addOnLayoutChangeListener((v, l, t, r, bb, ol, ot, or, ob) -> {
            if (r - l != or - ol) applyNavLayout(r - l);
        });

        // 전체화면 영상 층 + 영상 조절 버튼 층 (VideoControls)
        a.overlay = a.video.buildLayers(root);

        a.reader.buildTtsBar(main);

        a.setContentView(root);
        a.theme.setupEdgeToEdge();
        a.theme.setLightNavBar();
    }

    /**
     * 주소창 줄 모양 (1.0.80 — 사용자가 그린 시안).
     * ① 홈·포커스 없음 = 미니 알약: 돋보기 + 입력칸만, 오른쪽 바깥은 ⛶ 하나.
     * ② 웹페이지·포커스 없음 = 지금까지의 `[방패 · 주소 · ☆ · ⟳ · →]` + `🌙` + `⇊` + `⛶`.
     * ③ 주소창을 누름(홈·웹페이지 모두) = 주변 버튼(방패·☆·⟳·⇊·⛶·쇼츠 칩)을 접고 알약이 전체 폭으로 퍼지며
     *    강조색 테두리 + 입력칸 오른쪽에 `✦ AI` 칩과 파란 `→`.
     * 주변 버튼의 보임/숨김을 각자 도우미가 정하므로(AutoScroll.updateButton·ShortcutFolderSheet.refreshStar·
     * VideoControls.updateFab 등) 여기서 그들을 다시 부르는 것이지, 그 파일들이 직접 이 함수를 부르지는 않는다.
     */
    void applyBarMode() {
        if (a.urlPill == null || a.urlBar == null) return;
        boolean focus = a.urlBar.hasFocus();
        boolean home = a.currentUrl == null || a.currentUrl.isEmpty() || MainActivity.isHome(a.currentUrl);
        // 알약 왼쪽: 누를 때·홈이면 돋보기 (2.0.25: 방패를 뺐으므로 웹페이지 보통 모양에서는 비어 있다 = 주소창이 그만큼 넓다)
        a.searchIcon.setVisibility(focus || home ? View.VISIBLE : View.GONE);
        a.tabs.updateTopButton(focus);
        // 주변 버튼은 누르면 접고, 입력칸 오른쪽에 ✦ AI 칩
        a.reloadBtn.setVisibility(focus ? View.GONE : View.VISIBLE);
        a.aiChip.setVisibility(focus ? View.VISIBLE : View.GONE);
        a.goBox.setVisibility(focus || !home ? View.VISIBLE : View.GONE);
        // 누르면 알약 전체 폭(강조색 테두리), 아니면 군더더기 없는 회색 알약
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(a.color(R.color.surface_variant));
        pill.setCornerRadius(a.dp(22));
        if (focus) pill.setStroke(a.dp(2), a.accent());
        // 2.0.73 누아르 스티치: 알약 모양을 따라 안쪽 3dp에 바느질 선 (누를 때는 강조 테두리만 — 겹쳐 지저분하지 않게)
        a.urlPill.setBackground(focus ? pill : Leather.withStitch(a, pill, Leather.STITCH_RECT, 3, 19));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setColor(a.color(R.color.accent_soft));
        chipBg.setCornerRadius(a.dp(16));
        a.aiChip.setBackground(chipBg);
        a.aiChipIcon.setColorFilter(a.accent());
        a.aiChipText.setTextColor(a.accent());
        // 알약 바깥 버튼들: 🌙·⇊·쇼츠 칩·⛶·☆ (누를 때는 접힙)
        a.autoScroll.updateButton();
        a.webDark.updateButton();
        a.yt.updateShortsButtons();
        a.video.updateFab();
        a.shortcuts.refreshStar();
        a.igLayout.updateTopButton(focus);   // 2.0.67 인스타 설정 버튼
        updateGo();
    }

    void updateUrlBar(String url) {
        a.yt.updateShortsButtons();
        applyBarMode();   // 홈 ↔ 웹페이지가 바뀌면 상단 바 모양도 (미니 ↔ 일반)
        if (a.urlBar.hasFocus()) return;
        a.urlBar.setText(MainActivity.isHome(url) ? "" : url);
    }

    void updateNav() {
        float dim = 0.38f;
        a.backItem.setAlpha(a.web.canGoBack() ? 1f : dim);
        a.fwdItem.setAlpha(a.web.canGoForward() ? 1f : dim);
        // 지금 홈 화면이면 홈 버튼을 강조색으로 (현재 위치 표시)
        a.homeBtn.setColorFilter(MainActivity.isHome(a.currentUrl) ? a.accent() : a.color(R.color.on_surface_variant));
    }

    /** 주소창의 → 동그라미 색 (강조색) */
    void repaintGo() {
        if (a.goBox == null) return;
        View circle = a.goBox.getChildAt(0);
        if (circle != null) {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(a.accent());
            circle.setBackground(g);
        }
    }

    /** 주소창의 → : 입력한 글자가 있을 때만 진하게 (주소창을 누른 동안은 늘 진하게) */
    void updateGo() {
        if (a.goBox == null || a.urlBar == null) return;
        boolean has = a.urlBar.getText().toString().trim().length() > 0;
        boolean focus = a.urlBar.hasFocus();
        a.goBox.setAlpha(has || focus ? 1f : 0.38f);
        a.goBox.setEnabled(has || focus);
    }

    void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(a.urlBar.getWindowToken(), 0);
    }

    // ------------------------------------------------------------------ 이동·주소창

    void go(String text) {
        String t = text.trim();
        if (t.isEmpty()) return;
        String url;
        if (t.matches("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")) {
            url = t;
        } else if (!t.contains(" ") && (t.contains(".") || t.startsWith("localhost"))) {
            url = "https://" + t;
        } else {
            url = searchUrl(t);
        }
        a.urlBar.clearFocus();
        hideKeyboard();
        if (!a.links.handleUrl(url)) a.web.loadUrl(url);
    }

    /** AI 답 보기: 네이버로 설정했으면 네이버 AI탭, 아니면 구글 AI 모드 */
    void goAi(String text) {
        String q = text == null ? "" : text.trim();
        if (q.startsWith("http://") || q.startsWith("https://")) q = "";
        if ("naver".equals(a.engineKey())) {
            if (q.isEmpty()) {
                a.toast("검색어를 먼저 입력해 주세요");
                return;
            }
            a.pendingNaverAi = true;
            a.urlBar.clearFocus();
            hideKeyboard();
            a.web.loadUrl(searchUrl(q));
            return;
        }
        String url = "https://www.google.com/search?udm=50";
        if (!q.isEmpty()) {
            try {
                url += "&q=" + URLEncoder.encode(q, "UTF-8");
            } catch (Exception ignored) {
            }
        }
        a.urlBar.clearFocus();
        hideKeyboard();
        a.web.loadUrl(url);
    }

    void goHome() {
        a.web.loadUrl(MainActivity.HOME_URL);
    }

    /** 홈 화면을 맨 위로 (날짜·시계가 주소창에 가리지 않게). 홈이 아니면 하는 일 없음 */
    void scrollHomeToTop() {
        if (a.web == null || !MainActivity.isHome(a.currentUrl)) return;
        a.web.scrollTo(0, 0);
        a.web.evaluateJavascript("window.scrollTo(0,0)", null);
    }

    /** 주소창 검색 — 고른 검색엔진으로 (주소 표·만들기는 SearchUrls.Pure 한 곳) */
    String searchUrl(String q) {
        return SearchUrls.Pure.byEngine(a.engineKey(), q);
    }
}
