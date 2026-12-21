package com.hsh.mybrowser;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

/**
 * 백그라운드 재생용 서비스.
 * 앱이 뒤로 가거나 화면이 꺼져도 시스템이 앱을 끄지 않게 하고,
 * 알림창·잠금화면·이어폰 버튼으로 재생/일시정지를 할 수 있게 한다.
 */
public class PlaybackService extends Service {

    static final String ACTION_UPDATE = "com.hsh.mybrowser.UPDATE";
    static final String ACTION_TOGGLE = "com.hsh.mybrowser.TOGGLE";
    static final String ACTION_CLOSE = "com.hsh.mybrowser.CLOSE";
    static final String EXTRA_TITLE = "title";
    static final String EXTRA_PLAYING = "playing";

    static final String CHANNEL = "playback";
    private static final int NOTIF_ID = 7;

    static volatile boolean running = false;

    private MediaSession session;
    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;
    private boolean playing = false;
    private boolean inForeground = false;
    private String title = "";

    @Override
    @SuppressWarnings("deprecation")
    public void onCreate() {
        super.onCreate();
        running = true;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "백그라운드 재생",
                NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);

        session = new MediaSession(this, "MyBrowser");
        session.setCallback(new MediaSession.Callback() {
            @Override
            public void onPlay() {
                MainActivity.mediaControl("play");
            }

            @Override
            public void onPause() {
                MainActivity.mediaControl("pause");
            }

            @Override
            public void onStop() {
                MainActivity.mediaControl("pause");
                stopSelf();
            }
        });
        session.setActive(true);

        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MyBrowser:playback");
        wakeLock.setReferenceCounted(false);
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "MyBrowser:playback");
            wifiLock.setReferenceCounted(false);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_UPDATE.equals(action)) {
            String t = intent.getStringExtra(EXTRA_TITLE);
            if (t != null) title = t;
            playing = intent.getBooleanExtra(EXTRA_PLAYING, playing);
        } else if (ACTION_TOGGLE.equals(action)) {
            MainActivity.mediaControl(playing ? "pause" : "play");
            playing = !playing;
        }
        showNotification();
        if (ACTION_CLOSE.equals(action)) {
            MainActivity.mediaControl("pause");
            stopSelf();
            return START_NOT_STICKY;
        }
        updateLocks();
        return START_NOT_STICKY;
    }

    private void updateLocks() {
        try {
            if (playing) {
                if (!wakeLock.isHeld()) wakeLock.acquire(6 * 60 * 60 * 1000L);
                if (wifiLock != null && !wifiLock.isHeld()) wifiLock.acquire();
            } else {
                if (wakeLock.isHeld()) wakeLock.release();
                if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
            }
        } catch (Exception ignored) {
        }
    }

    private void showNotification() {
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build());
        String shown = title == null || title.trim().isEmpty() ? "내 브라우저" : title;
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, shown)
                .putString(MediaMetadata.METADATA_KEY_ARTIST,
                        playing ? "▶ 백그라운드 재생 중 · 내 브라우저" : "❚❚ 일시정지됨 · 내 브라우저")
                .build());

        int imm = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        Intent open = new Intent(this, MainActivity.class)
                .setAction(Intent.ACTION_MAIN)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent content = PendingIntent.getActivity(this, 0, open, imm);
        PendingIntent toggle = PendingIntent.getService(this, 1,
                new Intent(this, PlaybackService.class).setAction(ACTION_TOGGLE), imm);
        PendingIntent close = PendingIntent.getService(this, 2,
                new Intent(this, PlaybackService.class).setAction(ACTION_CLOSE), imm);

        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_play)
                .setContentTitle(shown)
                .setContentText(playing ? "▶ 백그라운드 재생 중" : "❚❚ 일시정지됨")
                .setSubText(playing ? "재생 중" : "일시정지")
                .setContentIntent(content)
                .setDeleteIntent(close)
                .setOngoing(playing)
                .setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, playing ? R.drawable.ic_pause : R.drawable.ic_play),
                        playing ? "일시정지" : "재생", toggle).build())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_close), "닫기", close).build())
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0, 1))
                .build();

        if (inForeground) {
            // 이미 실행 중이면 알림만 바꿈
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            nm.notify(NOTIF_ID, n);
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIF_ID, n);
            }
            inForeground = true;
        } catch (Exception e) {
            // 실패를 숨기지 않음: 로그 + 앱에 한 번 알림 (심사 기기 등에서 원인을 알 수 있게)
            Log.w(MainActivity.TAG, "startForeground 실패", e);
            MainActivity.playbackProblem(e.getClass().getSimpleName());
            stopSelf();
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // 최근 앱 목록에서 앱을 밀어서 닫으면 재생도 멈춤
        MainActivity.mediaControl("pause");
        stopSelf();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        running = false;
        playing = false;
        updateLocks();
        if (session != null) session.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
