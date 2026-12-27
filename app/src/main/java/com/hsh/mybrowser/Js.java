package com.hsh.mybrowser;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * 웹페이지에 넣는 스크립트 모음. 실제 코드는 app/src/main/assets/js/*.js 에 있음
 * (각 파일 맨 위 주석에 용도). 앱 시작 때 한 번 읽어 둠.
 */
final class Js {
    static String PAGE_HOOK, KEEP_VISIBLE, AD_HIDE, ASPECT, SHORTS_NEXT, YT_QUALITY,
            NAVER_AI_TAB, PAGE_TEXT, SELECTION, VIDEO_ZOOM, FORCE_ZOOM,
            TRANSLATE, MEDIA_CONTROL, AUTO_SCROLL, HAS_VIDEO, AUDIO_HUB, AV_SYNC, SOUND_FX, IG_FIT, IG_EXPLORE, IG_FULL, IG_NEXT, VIDEO_FX, VIDEO_FILTER,
            VIDEO_SPEED, VIDEO_SEEK, VIDEO_QUALITY, YT_RESUME, YT_AD_RELOAD, YT_UNMUTE, VOICE_FILL, WEB_DARK,
            EXT_YT_LR, TAP_HIGHLIGHT, YT_AD_SCRUB;

    private Js() {
    }

    static void init(Context c) {
        if (PAGE_HOOK != null) return;
        PAGE_HOOK = read(c, "page_hook.js");
        KEEP_VISIBLE = read(c, "keep_visible.js");
        AD_HIDE = read(c, "ad_hide.js");
        ASPECT = read(c, "aspect.js");
        SHORTS_NEXT = read(c, "shorts_next.js");
        YT_QUALITY = read(c, "yt_quality.js");
        NAVER_AI_TAB = read(c, "naver_ai_tab.js");
        PAGE_TEXT = read(c, "page_text.js");
        SELECTION = read(c, "selection.js");
        VIDEO_ZOOM = read(c, "video_zoom.js");
        FORCE_ZOOM = read(c, "force_zoom.js");
        TRANSLATE = read(c, "translate_pick.js");
        MEDIA_CONTROL = read(c, "media_control.js");
        AUTO_SCROLL = read(c, "auto_scroll.js");
        HAS_VIDEO = read(c, "has_video.js");
        AUDIO_HUB = read(c, "audio_hub.js");   // 2.0.75 공유 소리 통로 (싱크·음장 효과가 같이 씀 — 둘보다 먼저)
        AV_SYNC = read(c, "av_sync.js");
        SOUND_FX = read(c, "sound_fx.js");   // 2.0.75 음장 효과 + 이퀄라이저 (SoundFx — 지워도 통로·싱크는 그대로)
        IG_FIT = read(c, "ig_fit.js");
        IG_EXPLORE = read(c, "ig_explore.js");   // 2.0.56 돋보기 1:1 칸
        IG_FULL = read(c, "ig_full.js");   // 2.0.66 사진·영상 전체 보이기
        IG_NEXT = read(c, "ig_next.js");
        VIDEO_FX = read(c, "video_fx.js");
        VIDEO_FILTER = read(c, "video_filter.js");   // 2.0.61 화질 필터
        VIDEO_SPEED = read(c, "video_speed.js");
        VIDEO_SEEK = read(c, "video_seek.js");
        VIDEO_QUALITY = read(c, "video_quality.js");
        YT_RESUME = read(c, "yt_resume.js");
        YT_AD_RELOAD = read(c, "yt_ad_reload.js");
        YT_UNMUTE = read(c, "yt_unmute.js");
        VOICE_FILL = read(c, "voice_fill.js");
        WEB_DARK = read(c, "web_dark.js");
        EXT_YT_LR = read(c, "ext_yt_lr.js");
        TAP_HIGHLIGHT = read(c, "tap_highlight.js");
        YT_AD_SCRUB = read(c, "yt_ad_scrub.js");   // 1.0.3 유튜브 광고 데이터 스크럽 + 즉시 넘기기
    }

    private static String read(Context c, String name) {
        try (InputStream in = c.getAssets().open("js/" + name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            // 끝에 줄바꿈을 붙여 두면 뒤에 다른 명령을 이어 붙여도 안전함
            return new String(out.toByteArray(), StandardCharsets.UTF_8) + "\n";
        } catch (IOException e) {
            return "";
        }
    }
}
