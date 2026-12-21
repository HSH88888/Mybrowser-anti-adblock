package com.hsh.mybrowser;

import android.webkit.JavascriptInterface;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.List;

/**
 * 웹페이지 → 앱 연결 (페이지 안에서 window.MyBrowser.함수() 로 부름).
 * 페이지 스크립트(assets/js)와 홈 화면(assets/home.html)이 부르는 함수는 전부 여기에 있음.
 * ※ 모든 웹사이트가 부를 수 있으므로, 설정을 바꾸는 함수는 홈 화면에서만 동작하게(isHome) 할 것.
 *   (1.0.130부터 예외 없음 — 유튜브 칩 줄의 setPlaySpeed를 없앴다)
 * ※ 이 함수들은 화면 스레드가 아닌 곳에서 불리므로, 화면을 건드릴 때는 a.runOnUiThread 로.
 */
public final class Bridge {
    final MainActivity a;

    Bridge(MainActivity a) {
        this.a = a;
    }

    /** 영상 옆 회색 확대 버튼(video_zoom.js): 영상을 들어 올리면 true → 주소창·메뉴 숨김 */
    @JavascriptInterface
    public void videoZoom(final boolean on) {
        a.runOnUiThread(() -> {
            if (on) a.video.startVideoZoom();
            else if (a.video.lifted) a.video.stopVideoZoom();
        });
    }

    /** 번역 모드(translate_pick.js)에서 누른 문장과 그 언어 → 아래 창에서 AI 번역 */
    @JavascriptInterface
    public void translatePick(final String text, final String lang) {
        a.runOnUiThread(() -> {
            if (a.translator.on) a.translator.ask(text, lang);
        });
    }

    /** AI 질문 모드에서 문장을 누름 → 그 문장 그대로(+ 뒤에 붙일 말) AI에게 (AI 모드가 켜져 있을 때만) */
    @JavascriptInterface
    public void askPick(final String text) {
        a.runOnUiThread(() -> {
            if (a.aiAsk.on) a.aiAsk.ask(text);
        });
    }

    @JavascriptInterface
    public void mediaState(final boolean playing, final String title) {
        a.runOnUiThread(() -> a.onMediaState(playing, title));
    }

    @JavascriptInterface
    public void askAi(final String q) {
        if (!MainActivity.isHome(a.currentUrl)) return;
        a.runOnUiThread(() -> a.bars.goAi(q));
    }

    /** 홈 화면의 폴더 타일을 누름 → 그 폴더의 바로가기 목록 시트를 연다 */
    @JavascriptInterface
    public void openShortcutFolder(final String folder) {
        if (!MainActivity.isHome(a.currentUrl)) return;
        a.runOnUiThread(() -> a.shortcuts.showFolder(folder == null ? "" : folder));
    }

    /** 홈 화면의 '바로가기' 편집에서 전체 목록을 열 때 */
    @JavascriptInterface
    public void openShortcuts() {
        if (!MainActivity.isHome(a.currentUrl)) return;
        a.runOnUiThread(() -> a.shortcuts.show());
    }

    /** 홈 그리드의 `🎤 말로 추가` 타일 → 시스템 음성 인식 (VoiceShortcutAdd) */
    @JavascriptInterface
    public void voiceShortcut() {
        if (!MainActivity.isHome(a.currentUrl)) return;
        a.runOnUiThread(() -> a.voice.start(""));
    }

    /** 홈 화면의 광고 차단 줄을 누름 → 방패 대화상자 (켜기/끄기·막은 개수) */
    @JavascriptInterface
    public void openShield() {
        if (!MainActivity.isHome(a.currentUrl)) return;
        a.runOnUiThread(() -> a.menu.showShieldDialog());
    }

    @JavascriptInterface
    public String getDials() {
        if (!MainActivity.isHome(a.currentUrl)) return "[]";
        return a.prefs.getString(Prefs.DIALS, MainActivity.DEFAULT_DIALS);
    }

    /**
     * 홈 그리드에서 타일을 끌어 순서를 바꿈: fromKey 타일을 at 자리(결과 순서 기준)로.
     * 키는 폴더면 "folder:이름", 사이트면 주소 (홈 타일 dataset.key와 같음).
     * 돌려주는 건 새 dials JSON — 홈 JS가 그것으로 다시 그린다. 못 하면 "".
     * ※ JS 쪽에서 불리므로 화면 스레드가 아니다 → 저장만(store.saveQuiet) 하고 화면은 JS가 다시 그린다.
     * ※ 저장이 실패하면(commit 실패) 성공한 것처럼 목록을 돌려주지 않고 "" — 홈은 지금 모습을 그대로 다시 그린다 (1.0.129).
     */
    @JavascriptInterface
    public String reorderDials(final String fromKey, final int at) {
        if (!MainActivity.isHome(a.currentUrl)) return "";
        List<ShortcutFolderStore.Pure.Item> all = a.shortcuts.store.all();
        List<ShortcutFolderStore.Pure.Item> next = ShortcutFolderStore.Pure.reorderTop(all, fromKey, at);
        if (next.equals(all)) return "";
        if (!a.shortcuts.store.saveQuiet(next)) return "";
        // 저장(clean 적용)된 것과 똑같은 목록을 돌려줘야 화면과 저장이 어긋나지 않는다
        return ShortcutFolderStore.Pure.write(ShortcutFolderStore.Pure.clean(next));
    }

    /**
     * 홈 그리드에서 사이트 타일을 다른 타일 위에 겹쳐 놓음 (fromKey → ontoKey).
     * - ontoKey 가 폴더면 그 폴더에 넣고, 홈 사이트면 둘을 담은 새 폴더를 만든다 (ShortcutFolderStore.Pure.group).
     * 돌려주는 건 새 dials JSON, 못 하는 조합(폴더를 끌었거나 대상이 폴더 안 사이트)이면 "".
     * ※ 저장이 실패하면(commit 실패) 성공한 것처럼 목록을 돌려주지 않고 "" — 홈은 지금 모습을 그대로 다시 그린다 (1.0.129).
     */
    @JavascriptInterface
    public String groupDials(final String fromKey, final String ontoKey) {
        if (!MainActivity.isHome(a.currentUrl)) return "";
        List<ShortcutFolderStore.Pure.Item> all = a.shortcuts.store.all();
        List<ShortcutFolderStore.Pure.Item> next = ShortcutFolderStore.Pure.group(all, fromKey, ontoKey);
        if (next == null) return "";
        if (!a.shortcuts.store.saveQuiet(next)) return "";
        return ShortcutFolderStore.Pure.write(ShortcutFolderStore.Pure.clean(next));
    }

    @JavascriptInterface
    public void saveDials(String json) {
        if (!MainActivity.isHome(a.currentUrl)) return;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.optJSONObject(i);
                if (o == null) return;
                if (!"folder".equals(o.optString("t"))) {
                    String u = o.optString("u", "").trim().toLowerCase(java.util.Locale.ROOT);
                    if (!(u.startsWith("http://") || u.startsWith("https://"))) return;
                }
            }
            a.prefs.edit().putString(Prefs.DIALS, json).apply();
        } catch (JSONException ignored) {
        }
    }

    @JavascriptInterface
    public String getTheme() {
        return String.format("#%06X", 0xFFFFFF & a.accent());
    }

    /** 다크 테마인지 (홈 HTML이 prefers-color-scheme과 별개로 앱이 고른 테마를 따르게) */
    @JavascriptInterface
    public boolean getDark() {
        return a.isNight();
    }

    /**
     * 지금 앱 테마의 이름표 ("light" · "dark" · "noir" — UiTheme.KEYS, 2.0.72) — 홈 HTML의 data-theme.
     * 읽기만 하고 아무것도 바꾸지 않으므로 어느 사이트가 불러도 괜찮다(getDark와 같은 급).
     */
    @JavascriptInterface
    public String getUiTheme() {
        return UiTheme.key(a.uiTheme());
    }

    @JavascriptInterface
    public String engineName() {
        return a.engineName();
    }

    /**
     * 유튜브 이중 자막 사전 카드의 🔊 — 단어를 영어 발음으로 들려준다 (2.0.29).
     * 기기 TTS를 쓰므로 페이지의 mp3(사전 API)가 없거나 재생이 막혀도 소리가 난다.
     * ※ 어느 사이트나 부를 수 있으므로 **확장이 켜져 있고 지금 주소가 유튜브일 때만** 통과 — 꺼져 있으면 아무 일도 없다(확장 격리).
     */
    @JavascriptInterface
    public void speak(final String word) {
        if (word == null || a.extensions == null) return;
        if (!a.extensions.isOn(ExtensionHub.Pure.EXT_YT_LR)) return;
        if (!ExtensionHub.Pure.matchesUrl(ExtensionHub.Pure.EXT_YT_LR, a.currentUrl)) return;
        a.extensions.speak(word);
    }

    /** 유튜브 이중 자막 — 전체화면 네이티브 오버레이로 현재 원어·한글 자막과 상태를 전달 (확장 켜짐 + 유튜브일 때만) */
    @JavascriptInterface
    public void ytSub(final String orig, final String ko, final boolean autoPause, final boolean showKo) {
        if (a.extensions == null) return;
        if (!a.extensions.isOn(ExtensionHub.Pure.EXT_YT_LR)) return;
        if (!ExtensionHub.Pure.matchesUrl(ExtensionHub.Pure.EXT_YT_LR, a.currentUrl)) return;
        a.extensions.onYtSubtitle(orig, ko, autoPause, showKo);
    }

    /** 유튜브 이중 자막 — 전체화면 네이티브 오버레이로 단어 사전 결과를 전달 (확장 켜짐 + 유튜브일 때만) */
    @JavascriptInterface
    public void ytDict(final String word, final String phonetic, final String ko, final String en) {
        if (a.extensions == null) return;
        if (!a.extensions.isOn(ExtensionHub.Pure.EXT_YT_LR)) return;
        if (!ExtensionHub.Pure.matchesUrl(ExtensionHub.Pure.EXT_YT_LR, a.currentUrl)) return;
        a.extensions.onYtDict(word, phonetic, ko, en);
    }

    /** 유튜브 이중 자막 — 전체화면 네이티브 사전 박스를 닫는다 (카드 바깥 한 번 톡으로 재생할 때, 2.0.38) */
    @JavascriptInterface
    public void ytDictClose() {
        if (a.extensions == null) return;
        if (!a.extensions.isOn(ExtensionHub.Pure.EXT_YT_LR)) return;
        if (!ExtensionHub.Pure.matchesUrl(ExtensionHub.Pure.EXT_YT_LR, a.currentUrl)) return;
        a.extensions.closeFsDict();
    }

    // ------------------------------------------------------------------ 단어장 (2.0.40)
    //   저장소는 브라우저 설정과 별개(`YtVocabStore` → SharedPreferences "myb_ext_vocab")이고,
    //   부르는 곳은 사전 카드(유튜브 이중 자막)이므로 **확장이 켜져 있고 지금이 유튜브일 때만** 통과시킨다(격리 원칙).

    /** 확장이 켜진 유튜브 페이지에서 온 요청인지 (단어장 메서드 공통 관문) */
    private boolean vocabOk() {
        if (a.extensions == null) return false;
        if (!a.extensions.isOn(ExtensionHub.Pure.EXT_YT_LR)) return false;
        return ExtensionHub.Pure.matchesUrl(ExtensionHub.Pure.EXT_YT_LR, a.currentUrl);
    }

    /**
     * 단어장에 담기 ↔ 빼기 — 돌려주는 값은 **지금 담겨 있는지** "1"/"0" (사전 카드의 ☆/★ 표시가 바로 고친다).
     * 저장은 화면 밖에서 불리므로 저장만 하고, 화면(토스트·전체화면 색칠)은 `a.runOnUiThread`로 알린다.
     */
    @JavascriptInterface
    public String vocabToggle(final String word, final String phonetic, final String ko,
                             final String enKo, final String en) {
        if (!vocabOk()) return "0";
        YtVocabStore.Pure.Item it = YtVocabStore.Pure.Item.of(word, phonetic, ko, enKo, en);
        if (it.key.isEmpty()) return "0";
        boolean saved = a.extensions.vocab().toggle(it);
        a.runOnUiThread(() -> a.toast(saved ? "단어장에 담았어요 · " + it.word : "단어장에서 뺐어요 · " + it.word));
        return saved ? "1" : "0";
    }

    /** 저장된 단어 키(소문자) 목록 — 페이지가 자막 문장의 단어를 금빛으로 색칠할 때 쓴다 */
    @JavascriptInterface
    public String vocabKeys() {
        if (!vocabOk()) return "[]";
        return a.extensions.vocab().keysJson();
    }

    /** 단어장에서 단어 빼기 (앱 화면에서 지울 때와 같은 저장소) */
    @JavascriptInterface
    public void vocabRemove(final String word) {
        if (!vocabOk()) return;
        a.extensions.vocab().remove(word);
    }

    /** ⭐ 단어장 — 저장한 단어 목록 창을 연다 */
    @JavascriptInterface
    public void vocabOpen() {
        if (!vocabOk()) return;
        a.runOnUiThread(() -> a.extensions.showVocab(0));
    }

    /** ⭐ 맞추기 — 저장한 단어로 4지선다/카드 뒤집기 창을 연다 */
    @JavascriptInterface
    public void vocabQuiz() {
        if (!vocabOk()) return;
        a.runOnUiThread(() -> a.extensions.showVocab(1));
    }

    /**
     * 유튜브 광고 자동 새로고침(yt_ad_reload.js)이 광고를 알아챘을 때 (2.0.48 — 확인용 알림).
     * kind = "reload"(새로고침함, n = 이 영상에서 몇 번째) · "limit"(감지했지만 2번 다 써서 그대로).
     * 유튜브 페이지에서만, `Prefs.YT_AD_NOTICE`가 켜져 있을 때만 토스트 — 다른 사이트는 아무 일도 없다.
     * 2.0.80: 횟수 제한을 안 켜면 n이 5를 넘을 수 있으므로 "(n번째)"로 알린다.
     */
    @JavascriptInterface
    public void ytAdEvent(final String kind, final int n) {
        if (!LinkRouter.isYouTube(a.currentUrl) || a.prefs == null || !Prefs.ytAdNotice(a.prefs)) return;
        final String msg = AdBlock.Pure.adNotice(kind, n, Prefs.ytAdLimit(a.prefs));
        if (msg.isEmpty()) return;
        a.runOnUiThread(() -> a.toast(msg));
    }

    @JavascriptInterface
    public String searchUrl(String q) {
        return a.bars.searchUrl(q == null ? "" : q);
    }

    @JavascriptInterface
    public int blockedTotal() {
        return a.adblock.blockedTotal.get();
    }
}
