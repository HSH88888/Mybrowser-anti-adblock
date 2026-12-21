package com.hsh.mybrowser;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/**
 * 앱이 꺼진 이유 기록 (2.0.47, 사용자 요청).
 *
 * <p>잡히지 않은 오류로 앱이 꺼지면 그 순간 오류 내용(종류·메시지·호출 위치)을 설정 파일에 저장하고(`commit` — 곧 프로세스가
 * 끝나므로 바로 쓴다), 원래 처리기(안드로이드의 '앱을 종료했습니다')로 넘긴다. 다음에 앱을 켜면 <b>"지난번에 앱이 꺼졌어요"</b>
 * 카드로 한 번 보여 주고 지운다. [복사]로 전체 내용을 클립보드에 담아 그대로 붙여 넣을 수 있다 — 추측 대신 원인을 본다.
 *
 * <p>처리기는 프로세스에 한 번만 건다(`installed`) — 테마를 바꿔 화면을 다시 만들어도 겹치지 않는다. 저장은 앱 Context로
 * 하므로 화면이 사라진 뒤의 오류도 남는다. R8이 이름을 바꾸면 기록이 읽기 어려우므로 `proguard-rules.pro`에서
 * `com.hsh.mybrowser` 이름과 줄 번호를 남긴다.
 *
 * <p>판단(글 만들기·요약)은 {@link Pure} (`tests/CrashLogCheck.java`).
 */
final class CrashLog implements Feature {
    final MainActivity a;
    private static volatile boolean installed = false;
    private static volatile Context app;
    private boolean shownThisRun = false;
    private Dialog card;

    CrashLog(MainActivity a) {
        this.a = a;
    }

    /** 처리기 걸기 — MainActivity.onCreate 맨 앞(기능 알림보다 먼저)에서 부른다: 화면을 만드는 도중의 오류도 남게 */
    static void install(Context c) {
        if (c == null) return;
        app = c.getApplicationContext();
        if (installed) return;
        installed = true;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                save(t, e);
            } catch (Throwable ignored) {
            }
            if (prev != null) prev.uncaughtException(t, e);
            else System.exit(10);
        });
    }

    private static void save(Thread t, Throwable e) {
        Context c = app;
        if (c == null) return;
        java.io.StringWriter sw = new java.io.StringWriter();
        e.printStackTrace(new java.io.PrintWriter(sw));
        String version = "";
        try {
            version = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        String text = Pure.format(System.currentTimeMillis(), version, t == null ? "" : t.getName(), sw.toString());
        c.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE).edit()
                .putString(Prefs.LAST_CRASH, text).commit();   // 곧 프로세스가 끝나므로 apply가 아닌 commit
    }

    /** 다음 실행 때 한 번 보여 주고 지운다 */
    @Override
    public void onResume() {
        if (shownThisRun || a.prefs == null) return;
        shownThisRun = true;
        String text = a.prefs.getString(Prefs.LAST_CRASH, "");
        if (text == null || text.isEmpty()) return;
        a.prefs.edit().remove(Prefs.LAST_CRASH).apply();
        a.ui.postDelayed(() -> show(text), 600);   // 첫 화면이 다 그려진 뒤에
    }

    private void show(final String text) {
        if (a.isFinishing() || a.isDestroyed()) return;
        LinearLayout box = SheetUi.card(a, 24);
        box.addView(SheetUi.heading(a, "지난번에 앱이 꺼졌어요", 17));
        LinearLayout body = SheetUi.body(a);
        body.addView(SheetUi.askText(a, Pure.summary(text) + "\n\n[복사]를 눌러 Claude에게 붙여 넣으면 원인을 바로 찾을 수 있어요.\n\n" + text),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView sv = SheetUi.scroll(a, body);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(220));
        slp.topMargin = a.dp(12);
        box.addView(sv, slp);
        final Dialog d = SheetUi.cardDialog(a, box);
        LinearLayout row = SheetUi.buttons(a, "닫기", v -> d.dismiss(), "복사", a.accent(), a.onAccent(), v -> {
            try {
                ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("앱 꺼짐 기록", text));
                a.toast("꺼진 이유를 복사했어요");
            } catch (RuntimeException ignored) {
            }
            d.dismiss();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = a.dp(16);
        box.addView(row, rlp);
        card = d;
        d.show();
    }

    @Override
    public void onDestroy() {
        if (card != null && card.isShowing()) card.dismiss();
        card = null;
    }

    /** 안드로이드 없이 확인하는 부분 (tests/CrashLogCheck.java) */
    static final class Pure {
        /** 저장 글 길이 상한 — 설정 파일이 커지지 않게 (오류 줄은 앞쪽이 중요하다) */
        static final int MAX = 6000;

        static String format(long timeMs, String version, String thread, String trace) {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.KOREA);
            f.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Seoul"));
            String head = "시각: " + f.format(new java.util.Date(timeMs))
                    + "\n버전: " + (version == null || version.isEmpty() ? "?" : version)
                    + "\n스레드: " + (thread == null || thread.isEmpty() ? "?" : thread) + "\n\n";
            String t = trace == null ? "" : trace.trim();
            String all = head + t;
            return all.length() > MAX ? all.substring(0, MAX) + "\n…(잘림)" : all;
        }

        /** 맨 위 두 줄 요약: 오류 종류·메시지 + 우리 코드에서 처음 나온 위치 */
        static String summary(String text) {
            if (text == null) return "원인: ?";
            String[] lines = text.split("\n");
            String cause = "", where = "";
            boolean pastHead = false;
            for (String raw : lines) {
                String l = raw.trim();
                if (!pastHead) {
                    if (l.isEmpty()) pastHead = true;   // 머리(시각·버전·스레드) 끝
                    continue;
                }
                if (cause.isEmpty() && !l.isEmpty()) cause = l;
                if (where.isEmpty() && l.startsWith("at com.hsh.mybrowser.")) where = l.substring(3);
                if (!cause.isEmpty() && !where.isEmpty()) break;
            }
            if (cause.isEmpty()) cause = "?";
            return "원인: " + cause + (where.isEmpty() ? "" : "\n위치: " + where);
        }
    }
}
