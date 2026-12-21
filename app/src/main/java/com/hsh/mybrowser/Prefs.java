package com.hsh.mybrowser;

import android.content.SharedPreferences;

/**
 * 저장되는 설정(SharedPreferences "settings")의 이름과 기본값을 한곳에 모음.
 * 새 설정을 만들 때는 여기에 이름을 추가하고, 여러 파일에서 읽는 설정은 아래 읽기 함수를 만들어
 * 기본값이 파일마다 달라지지 않게 할 것.
 * ※ 이름(문자열)을 바꾸면 사용자 폰에 저장된 기존 설정이 사라지므로 바꾸지 말 것.
 */
final class Prefs {
    private Prefs() {
    }

    static final String FILE = "settings";

    // 화면·검색
    static final String UI_THEME = "uiTheme";        // int, 앱 테마 번호 (UiTheme: 0 화이트 · 1 다크 · 2 누아르) · 없으면 시스템 따름
    static final String SOUND_FX = "soundFx";         // int 음장 효과 번호 0=원음 (SoundFx.Pure.NAMES), 끌 때까지 유지 (2.0.75)
    static final String SOUND_FX_K = "soundFxK";      // + 효과 번호 → int 강도 0~100 (처음 60, 2.0.75)
    static final String SOUND_FX_EQ = "soundFxEq";    // "0,0,0,0,0,0,0" 이퀄라이저 7밴드 dB -12~12 (2.0.75)
    static final String LOAD_METER = "loadMeter";   // boolean, 영상 재생 중 CPU·RAM 작게 표시 — 기본 꺼짐 (2.0.74 LoadMeter)
    static final String NOIR_STITCH = "noirStitch";   // boolean, 누아르 스티치(바느질 선) — 기본 켬 (2.0.73 Leather)
    static final String UI_THEME_NIGHT = "uiThemeNight";   // int, 마지막으로 고른 어두운 테마 (웹 다크 연동이 켤 때 돌아갈 곳, 2.0.72)
    // (옛 이름 "theme" = 테마 색 6가지 번호 — 1.0.83에서 없앴다. 폰에 남은 값은 읽지 않으므로 그냥 둔다)
    static final String RELOAD_URL = "reloadUrl";    // String, 테마를 바꿔 화면을 다시 만들 때 이어 열 페이지 (MainActivity)
    static final String ENGINE = "engine";           // String, naver/google/daum
    static final String DIALS = "dials";             // String(JSON), 홈 바로가기 + 폴더 (ShortcutFolderStore)
    static final String DIALS_BROKEN = "dialsBroken"; // String, 읽지 못한 옛 바로가기 값 사본 (앱이 죽지 않게 보관만)
    static final String SHORTCUT_STAR_FOLDER = "shortcutStarFolder"; // String, ☆으로 담을 폴더 이름 ("" = 홈)
    static final String TEXT_ZOOM = "textZoom";      // int, 웹 글자 크기 % ('모든 사이트 기본')
    static final String SITE_TEXT_ZOOM = "siteTextZoom"; // String(JSON), 사이트별 글자 크기 {"instagram.com":120} (SiteTextZoom)
    static final String DESKTOP = "desktop";         // boolean, PC 버전으로 보기
    static final String FORCE_ZOOM = "forceZoom";    // boolean, 손가락 확대 항상 허용
    static final String WEB_DARK = "webDark";        // boolean, 웹페이지 다크 모드 (🌙 버튼 · 기본 꺼짐, WebDarkMode)
    static final String THEME_LINK_WEB_DARK = "themeLinkWebDark"; // boolean, 테마를 바꿀 때 웹페이지 다크 모드도 함께 (기본 꺼짐 — 1.0.110 WebDarkMode·MenuDialogs)
    static final String BAR_HIDE_SCROLL = "barHideScroll"; // boolean, 일반 화면에서 아래로 스크롤하면 상·하단 바 숨김 (**기본 꺼짐** — 2.0.26: 기본은 고정, 원하는 사람만 더보기 › 앱 설정에서 켠다. FullscreenBar·MenuDialogs)
    static final String IMMERSIVE_BAR_HIDE = "immersiveBarHide"; // boolean, ⛶ 전체 페이지에서 위·아래 바 자동 숨김 (**기본 켜짐** — 2.0.26 FullscreenBar·MenuDialogs)
    static final String EXT_POPUP_PREFIX = "ext_popup_"; // String 앞에 붙임, 확장을 떠 있는 팝업으로 볼지 "ext_popup_yt_lr" (기본 꺼짐 = 하단 바 위 고정 — 2.0.26 ExtensionHub)

    // 광고 차단
    static final String ADBLOCK = "adblock";         // boolean
    static final String BLOCKED_TOTAL = "blockedTotal"; // int, 지금까지 막은 개수
    static final String YT_AD_LIMIT = "ytAdLimit";   // boolean, 유튜브 광고 새로고침을 영상당 5번으로 제한 (**기본 꺼짐 = 무제한**, 2.0.80)

    // 영상
    static final String BG_PLAY = "bgPlay";          // boolean, 백그라운드 재생
    static final String ASPECT = "aspect";           // int, 전체화면 비율 (VideoControls.ASPECT_NAMES)
    static final String SHORTS_NEXT = "shortsNext";  // boolean, 쇼츠 자동 넘김
    static final String YT_QUALITY = "ytQuality";    // int, YouTubeTools.YTQ_RANKS
    static final String VIDEO_FX_PRESETS = "videoFxPresets"; // String "이름~on=1;br=…|이름~…|" 색감 저장 칸 3개 (VideoFx, 2.0.68)
    static final String VIDEO_FILTER_K = "videoFilterK"; // + 필터 번호(1~10) → int 강도 % 0~150 (처음 100), VideoFilter, 2.0.62
    static final String VIDEO_FILTER = "videoFilter"; // int 0=원본, 1~6 화질 필터(80년대 비디오…흑백), 끌 때까지 유지, VideoFilter, 2.0.61
    static final String VIDEO_FX = "videoFx";        // String "on=0;br=0;ct=0;gm=0;sa=0;tp=0;tn=0;r=0;g=0;b=0;nz=0;sp=0", 화질 색감 조절 (VideoFx.Pure, 2.0.63 — 예전 grain·sharp·color는 옮겨 읽음)
    static final String PLAY_SPEED = "playSpeed";    // int, 재생 속도 % (50·75·100·125·150·175·200·250·300, 기본 100 — PlaybackSpeed.Pure)
    static final String YT_RESUME = "ytResume";      // boolean, 유튜브 이어보기 (기본 켬)

    // 읽어주기
    static final String TTS_RATE = "ttsRate";        // float
    static final String TTS_PITCH = "ttsPitch";      // float
    static final String TTS_VOICE = "ttsVoice";      // String, 목소리 이름 ("" = 기본)
    static final String TTS_ENGINE = "ttsEngine";    // String, 음성 엔진 패키지 ("" = 휴대폰 기본)

    // 자동 스크롤
    static final String AUTO_SCROLL_SPEED = "autoScrollSpeed"; // int 0~2, AutoScroll.SPEEDS 번호 (기본 1 = 중간)
    static final String AUTO_SCROLL_SPEEDS = "autoScrollSpeeds"; // String "40,90,180", 세 단계의 px/초 (AutoScroll.Pure.parse)

    // 번역
    static final String TR_LANGS = "trLangs";        // String, 색을 칠할 언어 "en,ko,..." (빈 값 = 색 없음, 번역은 모든 언어)
    static final String TR_COLORS = "trColors";      // String, 언어별 고른 색 "en:#6edc46,ko:#ffa032" (없는 언어는 기본 색)
    static final String TR_PROMPT_FOREIGN = "trPromptForeign"; // String, 文 해석 요청 문구 1(외국어→한국어, {언어}), 없음 = 기본 문구, "" = 문장만
    static final String TR_PROMPT_KO = "trPromptKo";           // String, 文 해석 요청 문구 2(한국어→영어)
    static final String TR_PROMPT_ANY = "trPromptAny";         // String, 文 해석 요청 문구 3(선택한 글, 언어 모름)

    // 마이크
    static final String MIC_SITES = "micSites";      // String, 마이크를 '허용'한 사이트 "a.com,b.com" (구글·네이버는 늘 허용)

    // 기타
    static final String NOTIF_ASKED = "notifAsked";  // boolean, 알림 권한을 물어봤는지
    static final String AI_ASK_TAIL = "aiAskTail";      // String, AI 질문 모드에서 문장 뒤에 붙일 말 ("" = 없음, AiAsk)
    static final String AI_ASK_CUSTOM = "aiAskCustom";  // String, '직접 입력'으로 마지막에 쓴 붙일 말 (목록에 '직접: …')
    static final String AI_COLOR = "aiColor";         // String, 1.0.108의 AI 한 색 "#rrggbb" — 1.0.109에서 AI_COLORS로 한 번 옮기고 지운다 (읽지 않음)
    static final String AI_LANGS = "aiLangs";         // String, AI 질문 모드에서 색을 칠할 언어 "en,ko,..." (빈 값 = 색 없음, 문장 질문은 모든 언어 — 1.0.109 AiAsk)
    static final String AI_COLORS = "aiColors";       // String, AI 질문 모드 언어별 색 "en:#1a73e8,ko:#d93025" (없는 언어는 AI 기본 색 — 1.0.109 AiAsk)
    static final String IG_EXPLORE_COVER = "igExploreCover"; // boolean, 돋보기 1:1 칸을 꽉 채우기(cover, 기본) / 전체 보이기(contain), IgLayout, 2.0.69
    static final String IG_FULL = "igFull";          // boolean, 인스타 영상 전체 보이기(위아래 안 자름, contain), IgLayout, 기본 켬, 2.0.66
    static final String IG_EXPLORE_FIT = "igExploreFit"; // boolean, 인스타 돋보기 격자를 1:1 칸(사진은 통째로 줄여 넣음), IgLayout, 기본 켬, 2.0.56
    static final String IG_FIT = "igFit";            // boolean, 인스타그램 펼친 화면에서도 휴대폰 모양 (IgLayout, 기본 켬)
    static final String AV_SYNC = "avSync";          // String(JSON) 출력별 싱크 보정 ms {"bt:8:Galaxy Buds3 Pro":-300,"speaker":0} (AvSync.Pure)
    static final String AV_SYNC_ON = "avSyncOn";      // boolean, 🎧 싱크 보정 사용 (기본 꺼짐 = 영상에 아무것도 안 넣음, AvSync)
    static final String RENDER_GONE_AT = "renderGoneAt"; // long, 웹 화면 엔진이 마지막으로 죽은 시각 ms — 20초 안에 또 죽으면 홈으로 (RenderRecovery, 2.0.44)
    static final String YT_FIRST_RELOAD = "ytFirstReload"; // boolean, 앱 실행 후 첫 유튜브 영상(쇼츠 제외)에서 한 번 새로고침 (기본 켬, YouTubeTools, 2.0.48)
    static final String MENU_GRID = "menuGrid";            // boolean, 더보기를 바둑판 모양으로 (기본 켬, 끄면 목록 모양, MenuGrid, 2.0.55)
    static final String YT_AD_NOTICE = "ytAdNotice";       // boolean, 광고 감지·새로고침을 토스트로 알림 (확인용, 기본 켬, Bridge.ytAdEvent, 2.0.48)
    static final String LAST_CRASH = "lastCrash";    // String, 앱이 꺼진 이유(시각·버전·오류 줄) — 다음 실행 때 한 번 보여 주고 지움 (CrashLog, 2.0.47)
    static final String NOTIF_HINT = "notifHint";    // boolean, 백그라운드 재생 때 '알림이 꺼져 있어요' 안내를 했는지 (한 번만)

    // ------------------------------------------------------------------ 여러 파일에서 읽는 설정

    static int textZoom(SharedPreferences p) {
        return p.getInt(TEXT_ZOOM, 100);
    }

    static boolean desktop(SharedPreferences p) {
        return p.getBoolean(DESKTOP, false);
    }

    static boolean forceZoom(SharedPreferences p) {
        return p.getBoolean(FORCE_ZOOM, true);
    }

    /** 웹페이지 다크 모드 (기본 꺼짐) — WebDarkMode·MenuDialogs가 함께 읽는다 */
    static boolean webDark(SharedPreferences p) {
        return p.getBoolean(WEB_DARK, false);
    }

    /** 테마(화이트·다크)와 웹페이지 다크 모드를 잇는 스위치 (기본 꺼짐 = 예전처럼 따로 켜고 끈다, 1.0.110) */
    static boolean themeLinkWebDark(SharedPreferences p) {
        return p.getBoolean(THEME_LINK_WEB_DARK, false);
    }

    /**
     * 일반 화면에서 아래로 스크롤하면 상·하단 바를 숨길지 (**기본 꺼짐** — 2.0.26에서 켜짐 → 고정으로 바꿈).
     * 사용자 말: "그냥 화면에서 툴바 사라지는 것 호불호 갈릴 기능이라 기본은 고정, 더보기에 설정 토글 만들어서 사용".
     * FullscreenBar가 읽고, 더보기 › 앱 설정의 스위치(MenuDialogs)가 끄고 켠다.
     */
    static boolean barHideOnScroll(SharedPreferences p) {
        return p.getBoolean(BAR_HIDE_SCROLL, false);
    }

    /**
     * `⛶` 전체 페이지에서 위·아래 바를 스크롤에 따라 숨길지 (**기본 켜짐** — 2.0.26).
     * 사용자 말: "확장 화면에서는 기본이 사라지는 것, 토글로 설정 가능".
     * FullscreenBar가 읽고, 더보기 › 앱 설정의 스위치(MenuDialogs)가 끄고 켠다 — 꺼도 시스템 바 숨김은 그대로.
     */
    static boolean immersiveBarHide(SharedPreferences p) {
        return p.getBoolean(IMMERSIVE_BAR_HIDE, true);
    }

    static int ytQuality(SharedPreferences p) {
        return p.getInt(YT_QUALITY, 9);
    }

    /** 재생 속도 % (목록에 없는 값이면 100) */
    static int playSpeed(SharedPreferences p) {
        return PlaybackSpeed.Pure.normalize(p.getInt(PLAY_SPEED, PlaybackSpeed.Pure.DEFAULT));
    }

    static boolean ytFirstReload(SharedPreferences p) {
        return p.getBoolean(YT_FIRST_RELOAD, true);
    }

    static boolean menuGrid(SharedPreferences p) {
        return p.getBoolean(MENU_GRID, true);
    }

    static boolean ytAdNotice(SharedPreferences p) {
        return p.getBoolean(YT_AD_NOTICE, true);
    }

    /**
     * 유튜브 광고 새로고침 횟수 제한 (**기본 꺼짐 = 무제한** — 2.0.80).
     * 사용자 말: "기본 옵션은 안 쓰고(무제한), 혹시 무한 루프에 빠지면 옵션으로 켠다".
     * AdBlock이 페이지에 넣는 `__mybYtAdLimit(...)`와 영상 › 광고 새로고침 횟수 제한 스위치가 함께 쓴다.
     */
    static boolean ytAdLimit(SharedPreferences p) {
        return p.getBoolean(YT_AD_LIMIT, false);
    }

    static boolean ytResume(SharedPreferences p) {
        return p.getBoolean(YT_RESUME, true);
    }

    /** ☆으로 담을 폴더 (마지막에 고른 곳, "" = 홈) */
    static String shortcutFolder(SharedPreferences p) {
        return p.getString(SHORTCUT_STAR_FOLDER, "");
    }

    static String ttsEngine(SharedPreferences p) {
        return p.getString(TTS_ENGINE, "");
    }

    static String ttsVoice(SharedPreferences p) {
        return p.getString(TTS_VOICE, "");
    }
}
