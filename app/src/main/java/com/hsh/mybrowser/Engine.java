package com.hsh.mybrowser;

/**
 * 2.0.79 — 마이브라우저 안티의 두뇌를 순수 Rust(`libmybengine.so`, arm64-v8a)로 옮긴 문.
 *
 * <p>Rust가 맡는 것: **광고 차단**(`adblock.txt` 도메인 해시 집합으로 하위 도메인까지) ·
 * **말·바로가기 매칭**(사이트 사전·명령 낱말·검색/입력 동사 표) · **자막 낱말 사전**(단어장 키 집합).
 * 자바가 그대로 맡는 것: 화면·WebView·설정·저장소. 규칙·사전 **표의 원본은 자바**(`VoiceShortcutAdd.Pure.SITES`,
 * `VoiceCommand.Pure`의 표)이고, 앱이 처음 부를 때 {@link #payload()}로 그대로 넘겨 엔진을 적재한다
 * — 표를 고칠 때 두 곳을 고칠 일이 없다.
 *
 * <p>※ `.so`가 없는 기기(예: x86 에뮬레이터·데스크톱 테스트)에서는 **조용히 자바 코드로 넘어간다**
 * (기능은 그대로, 속도만 다르다). 그래서 부르는 곳은 한 가지 규칙만 지킨다 —
 * <b>돌려준 값이 `-1`(int) 또는 `null`(문자열·배열)이면 원래 자바 코드로 계속 간다.</b>
 *
 * <p>※ 클래스 이름(`Engine`)과 native 메서드 이름은 R8이 바꾸지 않는다(`proguard-rules.pro`) —
 * 이름이 바뀌면 JNI가 함수를 찾지 못해 엔진이 붙지 않는다.
 */
final class Engine {

    /** 엔진 판 — `.so`와 자바가 맞는지 확인하는 값 (Rust `ENGINE_VERSION`과 같아야 함)
     *  2: 광고 차단을 Brave adblock-rust로 올림 (URL·리소스 종류·예외·코스메틱) */
    static final int VERSION = 2;

    /** 0 = 아직 안 열어 봄, 1 = 엔진 씀, 2 = 엔진 없음(자바로) */
    private static volatile int state;

    private Engine() {
    }

    /** 엔진이 쓸 수 있는지 (처음 한 번만 `.so`를 연다) */
    static boolean ready() {
        if (state == 0) ensure();
        return state == 1;
    }

    private static synchronized void ensure() {
        if (state != 0) return;
        try {
            System.loadLibrary("mybengine");
            state = nativeInit(payload()) && nativeVersion() == VERSION ? 1 : 2;
        } catch (Throwable t) {
            state = 2;   // .so가 없거나 휴대폰 구조가 다르다 — 자바 코드로 계속
        }
    }

    /** 부르다 실패하면 그 뒤로는 자바 코드만 쓴다 (앱을 멈추지 않는다) */
    private static void down() {
        state = 2;
    }

    /**
     * 자바 표 → 엔진에 넘길 글.
     * 줄 = `종류 TAB 값…`, 목록 값은 `|`로 잇는다 (`VoiceData::parse`가 읽는다).
     */
    private static String payload() {
        return VoiceShortcutAdd.Pure.engineSites() + VoiceCommand.Pure.engineRules();
    }

    /** 자바 배열 → `가|나|다` */
    static String list(String[] items) {
        StringBuilder b = new StringBuilder();
        for (String s : items) {
            if (s == null || s.isEmpty()) continue;
            if (b.length() > 0) b.append('|');
            b.append(s);
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ 광고 차단

    /** 차단 목록을 엔진에 채운다. 돌려주는 값은 읽은 규칙 수(-1 = 엔진 없음) */
    static int adBlockLoad(String rules) {
        if (!ready()) return -1;
        try {
            return nativeAdBlockLoad(rules);
        } catch (Throwable t) {
            down();
            return -1;
        }
    }

    /** 사용자 목록(`adblock.txt`) + EasyList + List-KR을 한 엔진으로 채운다 (-1 = 엔진 없음) */
    static int adBlockLoadLists(String custom, String easylist, String listKr) {
        if (!ready()) return -1;
        try {
            return nativeAdBlockLoadLists(custom, easylist, listKr);
        } catch (Throwable t) {
            down();
            return -1;
        }
    }

    /** 1 = 막음, 0 = 통과, -1 = 엔진 없음(또는 규칙이 아직 없음) */
    static int adBlocked(String host) {
        if (state != 1) return -1;
        try {
            return nativeAdBlocked(host);
        } catch (Throwable t) {
            down();
            return -1;
        }
    }

    /**
     * URL + 이 요청이 일어난 페이지(source) + 요청 종류(script·image·stylesheet·xhr·sub_frame·other)로 판정.
     * 1 = 막음, 0 = 통과, -1 = 엔진 없음(자바 호스트 목록으로 넘어감)
     */
    static int adBlockedRequest(String url, String sourceUrl, String requestType) {
        if (state != 1) return -1;
        try {
            return nativeAdBlockedRequest(url, sourceUrl == null ? "" : sourceUrl,
                    requestType == null ? "other" : requestType);
        } catch (Throwable t) {
            down();
            return -1;
        }
    }

    /**
     * 이 페이지에 넣을 코스메틱 광고 숨김 JS (adblock-rust `url_cosmetic_resources`).
     * null = 엔진 없음 → 앱은 기존 ad_hide.js만 넣는다.
     */
    static String adBlockCosmetic(String pageUrl) {
        if (state != 1) return null;
        try {
            return nativeAdBlockCosmetic(pageUrl == null ? "" : pageUrl);
        } catch (Throwable t) {
            down();
            return null;
        }
    }

    /** 엔진이 든 규칙 수 (-1 = 엔진 없음) */
    static int adBlockCount() {
        if (state != 1) return -1;
        try {
            return nativeAdBlockCount();
        } catch (Throwable t) {
            down();
            return -1;
        }
    }

    // ------------------------------------------------------------------ 말·바로가기 매칭

    /** 말한 문장이 브라우저 명령이면 번호, 아니면 0 (-1 = 엔진 없음) */
    static int command(String said) {
        if (state != 1) return -1;
        try {
            return nativeCommand(said);
        } catch (Throwable t) {
            down();
            return -1;
        }
    }

    /** 사이트 이름만 남긴 글 (-1/null = 엔진 없음) */
    static String siteQuery(String said) {
        if (state != 1) return null;
        try {
            return nativeSiteQuery(said);
        } catch (Throwable t) {
            down();
            return null;
        }
    }

    /** 말한 문장 → 사이트 {이름, 주소} · 빈 배열 = 사전에 없음 · null = 엔진 없음 */
    static String[] lookup(String said) {
        if (state != 1) return null;
        try {
            return nativeLookup(said);
        } catch (Throwable t) {
            down();
            return null;
        }
    }

    /** 사이트 지정 검색 → {사이트, 검색어} · 빈 배열 = 아님 · null = 엔진 없음 */
    static String[] siteSearch(String said) {
        if (state != 1) return null;
        try {
            return nativeSiteSearch(said);
        } catch (Throwable t) {
            down();
            return null;
        }
    }

    /** 지금 페이지에 입력·검색 → {검색어, "1"/"0"(검색까지)} · 빈 배열 = 아님 · null = 엔진 없음 */
    static String[] fill(String said) {
        if (state != 1) return null;
        try {
            return nativeFill(said);
        } catch (Throwable t) {
            down();
            return null;
        }
    }

    // ------------------------------------------------------------------ 자막 낱말 사전

    /** 단어장 키 목록(JSON 배열)을 엔진에 채운다 (-1 = 엔진 없음) */
    static int vocabLoad(String keysJson) {
        if (!ready()) return -1;
        try {
            return nativeVocabLoad(keysJson);
        } catch (Throwable t) {
            down();
            return -1;
        }
    }

    /** 1 = 담긴 단어, 0 = 아님, -1 = 엔진 없음 */
    static int vocabHas(String token) {
        if (state != 1) return -1;
        try {
            return nativeVocabHas(token);
        } catch (Throwable t) {
            down();
            return -1;
        }
    }

    /** 낱말 앞뒤 문장부호 떼기 (null = 엔진 없음) */
    static String vocabClean(String raw) {
        if (state != 1) return null;
        try {
            return nativeVocabClean(raw);
        } catch (Throwable t) {
            down();
            return null;
        }
    }

    /** 비교용 키(소문자·공백 제거) (null = 엔진 없음) */
    static String vocabKey(String word) {
        if (state != 1) return null;
        try {
            return nativeVocabKey(word);
        } catch (Throwable t) {
            down();
            return null;
        }
    }

    /** 엔진이 들고 있는 단어장 키 수 (-1 = 엔진 없음) */
    static int vocabSize() {
        if (state != 1) return -1;
        try {
            return nativeVocabSize();
        } catch (Throwable t) {
            down();
            return -1;
        }
    }

    // ------------------------------------------------------------------ native (Rust)

    private static native int nativeVersion();

    private static native boolean nativeInit(String payload);

    private static native int nativeAdBlockLoad(String rules);

    private static native int nativeAdBlockLoadLists(String custom, String easylist, String listKr);

    private static native int nativeAdBlocked(String host);

    private static native int nativeAdBlockedRequest(String url, String sourceUrl, String requestType);

    private static native String nativeAdBlockCosmetic(String pageUrl);

    private static native int nativeAdBlockCount();

    private static native int nativeCommand(String said);

    private static native String nativeSiteQuery(String said);

    private static native String[] nativeLookup(String said);

    private static native String[] nativeSiteSearch(String said);

    private static native String[] nativeFill(String said);

    private static native int nativeVocabLoad(String keysJson);

    private static native int nativeVocabHas(String token);

    private static native String nativeVocabClean(String raw);

    private static native String nativeVocabKey(String word);

    private static native int nativeVocabSize();
}
