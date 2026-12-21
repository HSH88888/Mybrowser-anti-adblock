package com.hsh.mybrowser;

import android.app.AlertDialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import java.lang.ref.WeakReference;

/**
 * 백그라운드 재생 알림 — 페이지·앱 소리 상태를 받아 PlaybackService 알림을 맞추고(update),
 * 알림이 꺼져 있으면 한 번 안내하며, 알림창·잠금화면의 재생/일시정지 명령을 페이지에 보낸다(control).
 *
 * <p>기능 도우미가 아니다 (Feature 알림을 받지 않음 — MainActivity가 직접 부름).
 * 알림 서비스(PlaybackService)가 부르는 정적 입구는 MainActivity에 남아 있다(playbackProblem·mediaControl).
 */
final class PlaybackHelper {

    final MainActivity a;

    private static boolean problemShown = false;

    PlaybackHelper(MainActivity a) {
        this.a = a;
    }

    /** 안드로이드 13+ 알림 권한 (처음 한 번만 물음) */
    void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !a.prefs.getBoolean(Prefs.NOTIF_ASKED, false)
                && a.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            a.prefs.edit().putBoolean(Prefs.NOTIF_ASKED, true).apply();
            a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 21);
        }
    }

    /** 페이지가 알려 준 재생 상태 (제목이 오면 알림에 보여 줄 제목도 바꿈) */
    void onMediaState(String title) {
        if (title != null && !title.isEmpty()) a.mediaTitle = title;
        update();
    }

    /** 백그라운드 재생 알림(PlaybackService)을 지금 상태에 맞춤 */
    void update() {
        boolean playing = a.bgAudible();
        if (!a.bgPlayOn || a.reader.ttsActive()) return;
        if (playing || PlaybackService.running) {
            if (playing && !PlaybackService.running) maybeNotificationHint();
            send(new Intent(a, PlaybackService.class)
                    .setAction(PlaybackService.ACTION_UPDATE)
                    .putExtra(PlaybackService.EXTRA_TITLE, a.mediaTitle)
                    .putExtra(PlaybackService.EXTRA_PLAYING, playing));
        }
    }

    /** 재생 알림 서비스에 보내기 (처음이면 포그라운드 서비스로 시작). 실패는 숨기지 않음 (로그 + 토스트 한 번) */
    void send(Intent i) {
        try {
            if (PlaybackService.running) a.startService(i);
            else a.startForegroundService(i);
        } catch (Exception e) {
            android.util.Log.w(MainActivity.TAG, "재생 알림 서비스를 시작하지 못함", e);
            String n = e.getClass().getSimpleName();
            problem(n.contains("ForegroundServiceStartNotAllowed") || n.contains("BackgroundServiceStartNotAllowed")
                    ? "앱이 화면에 없을 때는 시작할 수 없었어요. 앱을 연 채로 다시 재생해 보세요"
                    : e instanceof SecurityException ? "권한 문제: " + e.getMessage() : n);
        }
    }

    /** 백그라운드 재생 알림을 못 띄움 → 한 번만 알림 (PlaybackService에서도 부름) */
    static void problem(String why) {
        WeakReference<MainActivity> ref = MainActivity.instance;
        MainActivity act = ref != null ? ref.get() : null;
        if (act == null) return;
        act.runOnUiThread(() -> {
            if (problemShown) return;
            problemShown = true;
            android.widget.Toast.makeText(act, "백그라운드 재생 알림을 띄우지 못했어요 (" + why + ")",
                    android.widget.Toast.LENGTH_LONG).show();
        });
    }

    /**
     * 처음 백그라운드 재생을 시작할 때 알림이 꺼져 있으면(권한 거부·앱 알림 끔·재생 채널 끔) 한 번만 안내 + 설정 열기.
     * 안드로이드 13+에서 미디어 알림은 권한 면제지만 삼성 등에서 꺼 두면 안 보일 수 있어서.
     */
    void maybeNotificationHint() {
        if (a.prefs.getBoolean(Prefs.NOTIF_HINT, false) || a.isFinishing() || !a.hasWindowFocus()) return;
        NotificationManager nm = (NotificationManager) a.getSystemService(MainActivity.NOTIFICATION_SERVICE);
        if (nm == null) return;
        boolean off = !nm.areNotificationsEnabled();
        NotificationChannel ch = nm.getNotificationChannel(PlaybackService.CHANNEL);
        if (ch != null && ch.getImportance() == NotificationManager.IMPORTANCE_NONE) off = true;
        if (!off) return;
        a.prefs.edit().putBoolean(Prefs.NOTIF_HINT, true).apply();
        new AlertDialog.Builder(a)
                .setTitle("알림이 꺼져 있어요")
                .setMessage("백그라운드 재생 중에 알림창·잠금화면의 재생 버튼이 안 보일 수 있어요. 알림을 켜 주세요.")
                .setPositiveButton("설정 열기", (d, w) -> {
                    try {
                        a.startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, a.getPackageName()));
                    } catch (Exception e) {
                        a.toast("설정을 열지 못했어요");
                    }
                })
                .setNegativeButton("나중에", null)
                .show();
    }

    void stop() {
        if (PlaybackService.running) {
            a.stopService(new Intent(a, PlaybackService.class));
        }
    }

    /** 알림창·잠금화면·이어폰 버튼에서 오는 명령 */
    void control(String cmd) {
        if (a.reader.ttsActive()) {
            if ("pause".equals(cmd)) a.reader.ttsPause();
            else a.reader.ttsResume();
            return;
        }
        a.web.evaluateJavascript(Js.MEDIA_CONTROL + "__mybMedia('" + ("pause".equals(cmd) ? "pause" : "play") + "');", null);
    }
}
