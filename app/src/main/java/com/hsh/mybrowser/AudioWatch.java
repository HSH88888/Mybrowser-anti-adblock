package com.hsh.mybrowser;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Handler;
import android.os.Looper;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 앱에서 소리가 실제로 나는지 (백그라운드 재생 판단을 page_hook.js 신호와 OR로 합침).
 * page_hook.js는 메인 문서에만 들어가서 iframe 속 영상(뉴스·블로그에 박힌 유튜브 등)이나, 넣기 전에 이미 시작된
 * 재생은 놓칠 수 있음 → 시스템의 '지금 소리를 내는 플레이어' 목록(AudioManager.AudioPlaybackCallback)을 봄.
 *
 * ※ 일반 앱이 받는 목록은 **모든 앱의 플레이어가 이름 없이(익명)** 들어 있어 어느 것이 우리 것인지 알 수 없음.
 *   그래서 '우리 앱이 화면에 있는 동안 새로 소리를 내기 시작한 미디어 플레이어'를 우리 것으로 봄
 *   (화면에 들어올 때 이미 나던 소리 = 다른 앱). 그 플레이어가 멈추면(목록에서 빠지면) 우리 것에서도 뺌.
 *   웹뷰 소리가 실제로 이렇게 잡히는지는 폰에서만 확인 가능 — 안 잡혀도 page_hook 경로는 그대로 동작함.
 */
final class AudioWatch implements Feature {
    final MainActivity a;

    AudioWatch(MainActivity a) {
        this.a = a;
    }

    private AudioManager am;
    private AudioManager.AudioPlaybackCallback cb;
    private boolean resumed = false;
    private final Set<AudioPlaybackConfiguration> ours = new HashSet<>();   // 우리 것으로 본 플레이어
    private final Set<AudioPlaybackConfiguration> others = new HashSet<>(); // 들어올 때 이미 나던 소리 (다른 앱)
    private boolean last = false;

    /** 우리 앱에서 소리가 나는 중인지 */
    boolean playing() {
        return !ours.isEmpty();
    }

    private static boolean mediaLike(AudioPlaybackConfiguration c) {
        AudioAttributes at = c.getAudioAttributes();
        if (at == null) return false;
        int u = at.getUsage();
        return u == AudioAttributes.USAGE_MEDIA || u == AudioAttributes.USAGE_GAME || u == AudioAttributes.USAGE_UNKNOWN;
    }

    private void start() {
        if (cb != null) return;
        try {
            am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            cb = new AudioManager.AudioPlaybackCallback() {
                @Override
                public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
                    update(configs);
                }
            };
            am.registerAudioPlaybackCallback(cb, new Handler(Looper.getMainLooper()));
        } catch (Exception e) {
            cb = null; // 안 되는 기기면 page_hook 신호만 씀
        }
    }

    private void update(List<AudioPlaybackConfiguration> configs) {
        Set<AudioPlaybackConfiguration> now = new HashSet<>();
        if (configs != null) for (AudioPlaybackConfiguration c : configs) if (mediaLike(c)) now.add(c);
        ours.retainAll(now);
        others.retainAll(now);
        if (resumed) {
            for (AudioPlaybackConfiguration c : now) if (!others.contains(c)) ours.add(c);
        }
        boolean p = playing();
        if (p != last) {
            last = p;
            a.onAppAudio(p);
        }
    }

    @Override
    public void onResume() {
        start();
        resumed = true;
        // 지금 나고 있는 소리 중 우리 것이 아닌 것 = 다른 앱 (예: 음악 앱이 뒤에서 재생 중)
        others.clear();
        try {
            if (am != null) {
                for (AudioPlaybackConfiguration c : am.getActivePlaybackConfigurations()) {
                    if (mediaLike(c) && !ours.contains(c)) others.add(c);
                }
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onPause() {
        resumed = false; // 뒤에 있는 동안 새로 나는 소리는 다른 앱 것일 수 있어 우리 것으로 안 봄
    }

    @Override
    public void onDestroy() {
        try {
            if (am != null && cb != null) am.unregisterAudioPlaybackCallback(cb);
        } catch (Exception ignored) {
        }
        cb = null;
        ours.clear();
    }
}
