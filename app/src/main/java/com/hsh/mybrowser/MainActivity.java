package com.hsh.mybrowser;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.ContextMenu;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.window.OnBackInvokedDispatcher;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 앱 뼈대 — 생명주기, 기능 알림(features), 공통 UI 부품(iconButton·색 토큰), 바로가기 추가.
 *
 * <p>큰 덩어리는 역할별 파일로 나가 있다 (동작은 그대로):
 * 화면 막대·주소창 = BrowserBars · 웹뷰 설정·클라이언트 = BrowserWebView ·
 * 테마·시스템 바 = ThemeHelper · 백그라운드 재생 알림 = PlaybackHelper.
 */
public class MainActivity extends Activity {

    // 기능별 도우미 (각 파일 참고)
    final ReadAloud reader = new ReadAloud(this);
    final VideoControls video = new VideoControls(this);
    final YouTubeTools yt = new YouTubeTools(this);
    final LinkRouter links = new LinkRouter(this);
    final AdBlock adblock = new AdBlock(this);
    final BrowserMenu menu = new BrowserMenu(this);
    final ShortcutFolderSheet shortcuts = new ShortcutFolderSheet(this);
    final AddressShortcutDrop shortcutDrop = new AddressShortcutDrop(this);   // 주소창 즐겨찾기 드롭다운 (2.0.82)
    final VoiceShortcutAdd voice = new VoiceShortcutAdd(this);
    final VoiceCommand voiceCmd = new VoiceCommand(this);
    final ToolsSheet tools = new ToolsSheet(this);
    final Translate translator = new Translate(this);
    final SiteTextZoom siteZoom = new SiteTextZoom(this);
    final ImageSearch imageSearch = new ImageSearch(this);
    final MicPermission mic = new MicPermission(this);
    final GeoPermission geo = new GeoPermission(this);
    final AutoScroll autoScroll = new AutoScroll(this);
    final VideoFx videoFx = new VideoFx(this);
    final VideoFilter videoFilter = new VideoFilter(this);   // 화질 필터 (2.0.61)
    final PlaybackSpeed speed = new PlaybackSpeed(this);
    final YouTubeResume ytResume = new YouTubeResume(this);
    final IgNext igNext = new IgNext(this);
    final ForceZoom forceZoom = new ForceZoom(this);
    final AudioWatch audio = new AudioWatch(this);
    final AvSync avSync = new AvSync(this);
    final LoadMeter loadMeter = new LoadMeter(this);
    final SoundFx soundFx = new SoundFx(this);   // 🎵 음장 효과 + 이퀄라이저 (2.0.75 — 떼어 내기 쉬운 묶음, SoundFx.java 머리말)   // 📊 부하 표시 — 영상 재생 중 CPU·RAM (2.0.74)
    final IgLayout igLayout = new IgLayout(this);
    final AiAsk aiAsk = new AiAsk(this);
    final EdgeSwipe edgeSwipe = new EdgeSwipe(this);
    final FullscreenBar fullscreenBar = new FullscreenBar(this);
    final WebDarkMode webDark = new WebDarkMode(this);
    final TabManager tabs = new TabManager(this);
    final ExtensionHub extensions = new ExtensionHub(this);
    final TapHighlight tapHighlight = new TapHighlight(this);
    final CrashLog crashLog = new CrashLog(this);

    // 화면을 맡는 조율 도우미 — 기능 알림은 받지 않는다 (features 아님, MainActivity가 직접 부름)
    final BrowserBars bars = new BrowserBars(this);
    final BrowserWebView webView = new BrowserWebView(this);
    final ThemeHelper theme = new ThemeHelper(this);
    final PlaybackHelper playback = new PlaybackHelper(this);

    /**
     * 알림을 받는 기능 목록 (Feature). **이 순서대로** 알림을 보냄 — 새 기능은 만들고 여기에 한 줄.
     * 순서가 동작에 영향을 주는 곳 (바꿀 때 조심):
     * - pageScript 이어 붙이는 순서: (PAGE_HOOK·KEEP_VISIBLE은 MainActivity) → adblock AD_HIDE → video VIDEO_ZOOM
     *   → igNext → forceZoom → igLayout(ig_fit — force_zoom 뒤) → videoFx → videoFilter(2.0.61) → speed → ytResume … → avSync
     * - onBack: **단계 순서**(`BackOrder.STAGES` — 열린 창·목록 → 전체화면·⛶)로 묻는다 (1.0.130).
     *   목록 순서는 pageScript 순서를 지키려고 그대로 두고, 각 기능이 `Feature.backStage()`로 단계를 말한다.
     * - onPageFinished: translator → autoScroll → yt, onThemeChanged: translator → autoScroll,
     *   onScreenChanged: translator → videoFx, onDestroy: reader → translator, onVideoUiChanged: autoScroll
     */
    final List<Feature> features = Collections.unmodifiableList(Arrays.asList(
            reader, siteZoom, adblock, video, igNext, forceZoom, igLayout, translator, autoScroll, yt,
            videoFx, videoFilter, speed, ytResume, links, tools, shortcuts, shortcutDrop, menu, imageSearch, mic, audio, avSync, soundFx, aiAsk,
            voice, voiceCmd, geo, tabs, extensions, edgeSwipe, fullscreenBar, webDark, tapHighlight, loadMeter, crashLog));   // voice = 말로 바로가기 추가 · voiceCmd = 하단 🎤 말로 이동·명령 · geo = 웹 지도 위치 · tabs = 창 목록 · extensions = 독립 확장 허브 · tapHighlight = 사진 글 터치 번쩍임 제거 (2.0.25)
            // edgeSwipe = 가장자리 스와이프 뒤로/앞으로 · fullscreenBar = ⛶ 하단 툴바 (pageScript·onBack 없음 → 순서 영향 없음, 1.0.96)
            // webDark = 🌙 웹페이지 다크 모드 (pageScript는 스타일 한 장만 넣어 다른 스크립트에 영향 없음 → 맨 뒤, 1.0.106)
            // soundFx = 음장 효과 (avSync 바로 뒤 — 둘 다 공유 소리 통로 audio_hub.js를 먼저 넣고, 두 번 넣어도 하나만 돎, 2.0.75)
            // loadMeter = 영상 재생 중 CPU·RAM 작은 표시 (pageScript·onBack 없음 → 순서 영향 없음, 2.0.74)
            // crashLog = 앱이 꺼진 이유를 다음 실행 때 보여 줌 (onResume만 → 순서 영향 없음, 2.0.47)
            // shortcutDrop = 주소창 즐겨찾기 드롭다운 (pageScript 없음 · onBack은 PANEL 단계 — 바로가기 카드 다음, 2.0.82)

    static final String HOME_URL = HomeUrl.HOME;

    /**
     * 앱 테마 — 목록·규칙은 {@link UiTheme} 한 곳 (2.0.72: 화이트 · 다크 · 누아르).
     * 1.0.83에서 색 6가지를 없앤 이유(테마마다 대비가 달라져 켜짐 표시가 안 보임)는 그대로라,
     * 새 테마는 색 토큰을 통째로 갖추고 대비를 UiThemeCheck로 확인한다. 고른 적이 없으면 휴대폰 설정을 따른다.
     * 아래 이름들은 예전 호출부를 위해 남겨 둔 별칭이다.
     */
    static final String[] UI_THEME_NAMES = UiTheme.NAMES;
    static final int UI_LIGHT = UiTheme.LIGHT, UI_DARK = UiTheme.DARK, UI_NOIR = UiTheme.NOIR,
            UI_FOLLOW = UiTheme.FOLLOW;

    /**
     * 이 화면을 만들 때 읽은 테마 저장값 (2.0.72) — attachBaseContext에서 정한다.
     * 테마를 고르면 저장값은 바로 바뀌지만 화면(자원·장식)은 다시 만들 때까지 예전 그대로라,
     * "지금 화면의 테마"는 저장값이 아니라 이 값으로 판단한다(누아르 장식·색표가 어긋나지 않게).
     */
    private int themeBuilt = UiTheme.FOLLOW;
    /** 누아르 색표 캐시 (자원 번호 → 색) — 자원 이름을 매번 찾지 않게 */
    private final android.util.SparseIntArray noirCache = new android.util.SparseIntArray();

    static final String[] ENGINE_KEYS = {"naver", "google", "daum"};
    static final String[] ENGINE_NAMES = {"네이버", "구글", "다음"};

    static final String DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36";

    static final String DEFAULT_DIALS = "["
            + "{\"n\":\"네이버\",\"u\":\"https://m.naver.com\"},"
            + "{\"n\":\"유튜브\",\"u\":\"https://m.youtube.com\"},"
            + "{\"n\":\"구글\",\"u\":\"https://www.google.com\"},"
            + "{\"n\":\"다음\",\"u\":\"https://m.daum.net\"},"
            + "{\"n\":\"쿠팡\",\"u\":\"https://m.coupang.com\"},"
            + "{\"n\":\"네이버 지도\",\"u\":\"https://m.map.naver.com\"},"
            + "{\"n\":\"나무위키\",\"u\":\"https://namu.wiki\"},"
            + "{\"n\":\"Claude\",\"u\":\"https://claude.ai\"},"
                + "{\"n\":\"인스타그램\",\"u\":\"https://www.instagram.com\"},"
                + "{\"n\":\"Threads\",\"u\":\"https://www.threads.com\"}"
            + "]";

    static final int REQ_FILE = 11;

    WebView web;
    EditText urlBar;
    ProgressBar progress;
    LinearLayout topBar;
    LinearLayout bottomBar;
    View divider;
    FrameLayout overlay;
    ImageButton fsFab;
    LinearLayout urlPill;
    /** 알약 왼쪽: 홈·포커스 때 돋보기 (2.0.25 — 방패는 상단 바에서 뺐다: 더보기 › 광고 차단) */
    ImageView searchIcon;
    /** ☆ 바로가기 — 포커스 때는 접음 (ShortcutFolderSheet.refreshStar) */
    View starBtn;
    /** 주소창을 누르면 입력칸 오른쪽에 나타나는 ✦ AI 칩 */
    LinearLayout aiChip;
    ImageView aiChipIcon;
    TextView aiChipText;
    boolean pendingNaverAi = false;

    FrameLayout rootView;
    LinearLayout mainView;
    int[] sysInsets = {0, 0, 0, 0};

    ImageButton reloadBtn;
    ImageView moreBtn;
    FrameLayout goBox;
    ImageView backBtn, fwdBtn, homeBtn;
    View backItem, fwdItem;
    final List<TextView> navLabels = new ArrayList<>();

    final Handler ui = new Handler(Looper.getMainLooper());

    ValueCallback<Uri[]> fileCallback;

    SharedPreferences prefs;

    volatile String currentUrl = "";
    /** 웹 화면 엔진이 죽어 화면을 다시 만드는 중 (RenderRecovery, 2.0.44) — 죽은 웹뷰 상태는 저장하지 않는다 */
    boolean renderGone = false;
    volatile boolean adblockOn = true;
    boolean bgPlayOn = true;
    boolean mediaPlaying = false;
    String mediaTitle = "";
    static WeakReference<MainActivity> instance;
    String defaultUA = "";
    long lastBackPress = 0;

    // ------------------------------------------------------------------ 생명주기

    /**
     * 앱 테마(화이트·다크)를 휴대폰 설정과 따로 고를 수 있게, uiMode만 바꾼 설정으로 감싼 바탕 Context를 쓴다.
     * 그러면 이 화면의 자원(values / values-night)이 고른 테마로 정해지고, WebView의
     * prefers-color-scheme도 같이 따라간다 (홈 HTML은 Bridge.getDark()로 한 번 더 맞춤).
     * 고른 적이 없으면(UI_FOLLOW) 아무 것도 감싸지 않고 지금처럼 휴대폰 다크 모드를 따른다.
     * ※ `applyOverrideConfiguration`은 쓰지 않는다 — 기기에 따라 예외가 날 수 있어
     *   `createConfigurationContext`(문서에 있는 방법)로 감싼다.
     */
    @Override
    protected void attachBaseContext(Context base) {
        int t = base.getSharedPreferences(Prefs.FILE, MODE_PRIVATE).getInt(Prefs.UI_THEME, UI_FOLLOW);
        // 2.0.72: 테마 번호가 아니면(고른 적 없음·예전/다음 APK의 모르는 값) 휴대폰 설정을 따른다 — 꺼지지 않게
        themeBuilt = UiTheme.valid(t) ? t : UI_FOLLOW;
        if (!UiTheme.valid(t)) {
            super.attachBaseContext(base);
            return;
        }
        // 어두운 바탕 테마(다크·누아르)는 시스템에 다크로 알린다 → values-night 자원·웹 prefers-color-scheme이 다크와 같다
        Configuration c = new Configuration(base.getResources().getConfiguration());
        c.uiMode = (c.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (UiTheme.night(t) ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        super.attachBaseContext(base.createConfigurationContext(c));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashLog.install(this);   // 앱이 꺼진 이유 기록 — 화면을 만드는 도중의 오류도 남게 맨 앞 (2.0.47)
        Js.init(this);
        prefs = getSharedPreferences(Prefs.FILE, MODE_PRIVATE);
        adblockOn = prefs.getBoolean(Prefs.ADBLOCK, true);
        adblock.blockedTotal.set(prefs.getInt(Prefs.BLOCKED_TOTAL, 0));
        bgPlayOn = prefs.getBoolean(Prefs.BG_PLAY, true);
        yt.shortsNextOn = prefs.getBoolean(Prefs.SHORTS_NEXT, false);
        instance = new WeakReference<>(this);
        playback.askNotificationPermission();
        video.aspectMode = prefs.getInt(Prefs.ASPECT, 0);
        if (video.aspectMode < 0 || video.aspectMode >= VideoControls.ASPECT_NAMES.length) video.aspectMode = 0;
        adblock.loadBlockList();

        bars.build();
        if (Build.VERSION.SDK_INT >= 33) {
            // 안드로이드 13+ 새 뒤로가기 방식 (안드로이드 16에서는 이 방식만 동작)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }
        webView.setup();
        applyTheme();

        Uri data = getIntent() != null ? getIntent().getData() : null;
        String again = prefs.getString(Prefs.RELOAD_URL, "");
        if (savedInstanceState != null && web.restoreState(savedInstanceState) != null) {
            // 이전 상태 복원 — 복원된 주소로 currentUrl을 **바로** 맞춘다 (1.0.113: 홈이면 페이지가 먼저 뜨고
            // 홈 스크립트가 getDials를 부를 때 currentUrl이 아직 ""라 바로가기가 빈 화면으로 그려졌다)
            currentUrl = HomeRestore.adopt(web.getUrl(), currentUrl);
            if (MainActivity.isHome(currentUrl)) {
                bars.updateUrlBar(currentUrl);   // 홈이면 주소창·상단 바도 홈 모양으로
                bars.updateNav();
            }
            prefs.edit().remove(Prefs.RELOAD_URL).apply();
        } else if (again != null && !again.isEmpty()) {
            // 테마를 바꿔 화면을 다시 만들었는데 웹 상태 복원이 안 된 경우: 보던 페이지를 그대로 연다
            prefs.edit().remove(Prefs.RELOAD_URL).apply();
            currentUrl = again;   // 홈이면 열자마자 getDials가 바로가기를 돌려주도록 (1.0.113)
            if (HomeRestore.reopenHome(again)) bars.goHome(); else web.loadUrl(again);
        } else if (LinkRouter.isWebUri(data)) {
            web.loadUrl(data.toString());
        } else {
            bars.goHome();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // 다른 앱이 보낸 주소는 http/https만 엶 (javascript:·file:·content: 등은 지금 페이지에서 실행될 수 있어 막음)
        if (intent != null && LinkRouter.isWebUri(intent.getData())) {
            web.loadUrl(intent.getData().toString());
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        // 엔진이 죽은 웹뷰의 상태를 저장하면 복원이 그 페이지를 또 열어 RenderRecovery의 '연달아 죽으면 홈' 판단을 건너뛴다
        if (!renderGone && web != null) web.saveState(outState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        for (Feature f : features) f.onResume();
    }

    /**
     * 창 포커스가 돌아오면 시스템 바를 다시 맞춘다 (1.0.129) — 알림창을 내렸다 올리거나 설정·다른 앱에
     * 다녀오면 안드로이드가 상태바·내비게이션 바를 다시 띄운 채로 돌려주는데, 전체화면이면 바로 다시 잠근다.
     * 판단·실행은 `ThemeHelper.syncSystemBars()` 한 곳 — 여기서는 부르기만 한다.
     */
    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && theme != null) theme.syncSystemBars();
    }

    @Override
    protected void onPause() {
        for (Feature f : features) f.onPause();
        // 백그라운드 재생 중이면 웹뷰를 멈추지 않음 (페이지 신호가 없어도 앱 소리가 나면 — iframe 영상 등)
        // 지금은 아직 화면에 있는 순간이라 알림 서비스를 시작할 수 있음 → 확실히 띄워 둠
        if (bgPlayOn && bgAudible()) {
            playback.update();
            toast("백그라운드에서 계속 재생해요 ▶");
        } else {
            web.onPause();
        }
        CookieManager.getInstance().flush();
        super.onPause();
    }

    /** 폴드 펴기·접기, 화면 회전 (manifest configChanges 때문에 화면을 다시 만들지 않고 여기로 옴) */
    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // 시스템 다크/라이트가 바뀌면 화면을 다시 만들지 않으므로 색을 직접 다시 읽는다 (features.onThemeChanged도 여기서)
        // 강제 테마(화이트·다크·누아르)를 골라 두었는데 자원의 uiMode가 시스템 쪽으로 풀렸으면 다시 만들어 되돌린다
        int forced = prefs.getInt(Prefs.UI_THEME, UI_FOLLOW);
        if (UiTheme.valid(forced) && isNight() != UiTheme.night(forced)) {
            ui.post(this::recreate);
            return;
        }
        applyTheme();
        for (Feature f : features) f.onScreenChanged();
        // 폴드를 펴고 접거나 돌리면 웹뷰 높이가 바뀌며 이전 스크롤이 남아 홈의 날짜·시계를 가린다
        // → 상태바 높이를 다시 받아 오고, 잠시 뒤(레이아웃이 끝난 뒤) 홈을 맨 위로 올린다
        if (rootView != null) rootView.requestApplyInsets();
        ui.postDelayed(bars::scrollHomeToTop, 120);
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        if (fileCallback != null) {
            fileCallback.onReceiveValue(null);
            fileCallback = null;
        }
        stopPlaybackService();
        for (Feature f : features) f.onDestroy();
        if (web != null) {
            web.stopLoading();
            web.removeJavascriptInterface("MyBrowser");
            ViewGroup parent = (ViewGroup) web.getParent();
            if (parent != null) parent.removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        handleBack();
    }

    void handleBack() {
        // 1) 열린 창·목록 → 2) 화면 모드(진짜 전체화면 → ⛶) — 단계·순서는 BackOrder 한 곳 (1.0.130).
        //    features 목록 순서는 페이지 스크립트를 넣는 순서라 그대로 두고, 뒤로 가기만 단계로 정렬해 묻는다.
        for (int i : BackOrder.order(features)) {
            if (features.get(i).onBack()) return;
        }
        // 3) 주소창(키보드) 접기 → 4) 웹뷰 뒤로 가기 → 5) 두 번 누르면 종료
        if (urlBar.hasFocus()) {
            urlBar.clearFocus();
            bars.hideKeyboard();
            bars.updateUrlBar(currentUrl);
            return;
        }
        if (web.canGoBack()) {
            web.goBack();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastBackPress < 2000) {
            finish();
        } else {
            lastBackPress = now;
            toast("한 번 더 누르면 종료돼요");
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (voiceCmd.onResult(requestCode, resultCode, data)) return;   // 🎤 말로 이동·명령 (VoiceCommand)
        if (voice.onResult(requestCode, resultCode, data)) return;   // 🎤 말로 바로가기 (VoiceShortcutAdd)
        if (requestCode == REQ_FILE && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCallback = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == MicPermission.REQ_RECORD_AUDIO) mic.onAppPermissionResult(grantResults);
        if (requestCode == GeoPermission.REQ_LOCATION) geo.onPermissionResult(grantResults);
    }

    @Override
    public void onCreateContextMenu(ContextMenu menu, View v, ContextMenu.ContextMenuInfo menuInfo) {
        super.onCreateContextMenu(menu, v, menuInfo);
        webView.onCreateContextMenu(menu, v);
    }

    /** 글자를 길게 눌러 선택하면 나오는 메뉴에 '읽어주기' 추가 */
    @Override
    public void onActionModeStarted(ActionMode mode) {
        super.onActionModeStarted(mode);
        webView.onActionModeStarted(mode);
    }

    // ------------------------------------------------------------------ 공통 UI 부품

    int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    /**
     * 화면 색 토큰 (values / values-night 의 같은 이름) — 모든 색은 여기를 지난다.
     * 2.0.72: 누아르는 자원은 다크를 쓰고 색만 {@link UiTheme#NOIR_COLORS}로 바꾼다(색표에 없는 이름은 다크 값).
     */
    int color(int res) {
        if (!noir()) return getColor(res);
        // Bridge(getTheme 등)는 웹뷰 스레드에서 부르므로 캐시는 잠그고 쓴다
        synchronized (noirCache) {
            int i = noirCache.indexOfKey(res);
            if (i >= 0) return noirCache.valueAt(i);
            Integer v = null;
            try {
                v = UiTheme.noirColor(getResources().getResourceEntryName(res));
            } catch (RuntimeException ignored) {
                // 이름을 못 찾으면 자원 값 그대로
            }
            int c = v != null ? v : getColor(res);
            noirCache.put(res, c);
            return c;
        }
    }

    /** 지금 화면이 누아르인지 (가죽결 바탕·은색 테두리·각진 카드) */
    boolean noir() {
        return UiTheme.noir(themeBuilt);
    }

    /** 시스템이 다크인지 (색을 다시 읽어야 하는지 판단) */
    boolean isNight() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    /**
     * 강조색 — 화이트·다크 두 테마의 유일한 포인트 색 (파랑). 두 테마 모두 바탕에서 확실히 보이도록
     * 각 색을 자원(values / values-night)에 따로 두었다 — 테마를 6가지로 나눌 때처럼 색을 섞어 보정하지 않는다.
     */
    int accent() {
        return color(R.color.accent);
    }

    /** 강조색을 바탕으로 칠한 곳(→ 동그라미·보내기)의 글자·아이콘 */
    int onAccent() {
        return color(R.color.on_accent);
    }

    /** 켜짐 칩·알약의 옅은 바탕 (강조색 글자가 잘 보이는 바탕) */
    int accentSoft() {
        return color(R.color.accent_soft);
    }

    /** AI 질문 모드 표시 색 (번역의 파랑과 구분되는 보라) */
    int aiAccent() {
        return color(R.color.ai_accent);
    }

    int aiOnAccent() {
        return color(R.color.ai_on_accent);
    }

    int aiSoft() {
        return color(R.color.ai_soft);
    }

    /** 주소창 안의 동그란 버튼 (→) — 강조색 원 + 그 위 글자색 화살표 */
    FrameLayout circleButton(int res, int bgColor, int tint, View.OnClickListener l) {
        FrameLayout box = new FrameLayout(this);
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        box.setBackgroundResource(tv.resourceId);
        View circle = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(bgColor);
        circle.setBackground(g);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER);
        box.addView(circle, clp);
        ImageView ic = new ImageView(this);
        ic.setImageResource(res);
        ic.setColorFilter(tint);
        ic.setScaleType(ImageView.ScaleType.CENTER);
        box.addView(ic, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        box.setOnClickListener(l);
        return box;
    }

    ImageButton iconButton(int res, int tint, View.OnClickListener l) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(res);
        b.setColorFilter(tint);
        b.setScaleType(ImageView.ScaleType.CENTER);
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        b.setBackgroundResource(tv.resourceId);
        b.setOnClickListener(l);
        return b;
    }

    // ------------------------------------------------------------------ 테마 (목록은 UiTheme)

    /**
     * 지금 화면의 테마 번호 (UiTheme.LIGHT · DARK · NOIR …) — 고른 적이 없으면 휴대폰 설정을 따른다.
     * 2.0.72: 예전에는 isNight()로만 정해 0/1뿐이었다 — 누아르도 어두운 바탕이라 isNight()만 보면 다크로 읽힌다.
     */
    int uiTheme() {
        return UiTheme.current(themeBuilt, isNight());
    }

    String uiThemeName() {
        return UiTheme.name(uiTheme());
    }

    /**
     * 앱 설정에서 테마를 고를 때. 테마 색은 자원(values / values-night)에서 오므로 화면을 다시 만든다
     * (recreate). 보던 페이지는 RELOAD_URL로 이어 열어 화면만 새로 그린다.
     */
    void setUiTheme(int idx) {
        // 2.0.72: 모르는 번호는 화이트로 (예전에는 다크가 아니면 전부 화이트 — 누아르가 화이트로 바뀌었다)
        int want = UiTheme.pick(idx);
        prefs.edit().putInt(Prefs.UI_THEME, want).apply();
        // 웹 다크 연동이 다시 어두운 쪽으로 돌아갈 때 쓸 "마지막 어두운 테마" (누아르 → 화이트 → 누아르)
        if (UiTheme.night(want)) prefs.edit().putInt(Prefs.UI_THEME_NIGHT, want).apply();
        if (want == uiTheme()) {
            // 같은 테마 — 다시 만들지 않는다 (고른 적 없이 휴대폰 설정을 따르던 것도 이제 그 값으로 고정)
            themeBuilt = want;
            toast("지금 " + UiTheme.name(want) + " 테마예요");
            applyTheme();
            return;
        }
        if (currentUrl != null && !currentUrl.isEmpty() && !isHome(currentUrl)) {
            prefs.edit().putString(Prefs.RELOAD_URL, currentUrl).apply();
        }
        toast(UiTheme.name(want) + " 테마로 바꿨어요");
        // 고르기 창이 닫힌 뒤에 다시 만들기 (누른 자리에서 바로 recreate하면 시트가 남은 채 다시 그려질 수 있다)
        ui.post(this::recreate);
    }

    /** 테마에 맞춰 화면 색을 다시 칠하고(ThemeHelper) 기능들에게 알린다 */
    void applyTheme() {
        theme.applyTheme();
        for (Feature f : features) f.onThemeChanged();
        // 홈은 HTML이라 테마 변수를 다시 칠하게 한다 (다크는 prefers-color-scheme + data-theme 둘 다)
        if (isHome(currentUrl)) {
            web.evaluateJavascript("window.refreshTheme && refreshTheme()", null);
        }
    }

    // ------------------------------------------------------------------ 페이지 스크립트·영상 상태 알림

    /**
     * 페이지마다 넣는 스크립트: 재생 상태 알리기(+백그라운드 재생) 뒤에 기능들의 pageScript를 목록 순서대로
     * (광고 자리 숨기기 → 영상 확대 버튼 → 인스타그램 넘겨보기 → 손가락 확대 → 화질 개선 → 재생 속도 → 유튜브 이어보기 → 유튜브 버튼 줄)
     */
    void injectScripts(WebView view) {
        String url = view.getUrl();
        StringBuilder js = new StringBuilder(Js.PAGE_HOOK);
        if (bgPlayOn) js.append(Js.KEEP_VISIBLE);
        for (Feature f : features) js.append(f.pageScript(url));
        view.evaluateJavascript(js.toString(), null);
    }

    /** ⛶ 전체 페이지·진짜 전체화면·영상 확대 상태가 바뀜 (VideoControls가 부름) → 기능들에 알림 */
    void onVideoUiChanged() {
        for (Feature f : features) f.onVideoUiChanged();
    }

    // ------------------------------------------------------------------ 주소·홈·검색엔진

    /** 홈 화면인지 — 규칙은 HomeUrl 한 곳 (1.0.130: 정확한 홈 주소 기준) */
    static boolean isHome(String url) {
        return HomeUrl.isHome(url);
    }

    String engineKey() {
        return prefs.getString(Prefs.ENGINE, "naver");
    }

    String engineName() {
        String k = engineKey();
        for (int i = 0; i < ENGINE_KEYS.length; i++) {
            if (ENGINE_KEYS[i].equals(k)) return ENGINE_NAMES[i];
        }
        return ENGINE_NAMES[0];
    }

    // ------------------------------------------------------------------ 바로가기

    void addDial(String name, String url) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(Prefs.DIALS, DEFAULT_DIALS));
            JSONObject o = new JSONObject();
            o.put("n", name);
            o.put("u", url);
            arr.put(o);
            prefs.edit().putString(Prefs.DIALS, arr.toString()).apply();
            toast("홈 화면에 추가했어요");
        } catch (JSONException e) {
            toast("추가하지 못했어요");
        }
    }

    /** 홈 바로가기 이름 묻기 — 1.0.90부터 둥근 카드(좁은 폭에서도 안 잘림) */
    void askAddDial(final String url, String suggestedName) {
        SheetUi.inputCard(this, "홈 바로가기 이름", "이름", suggestedName, 40, "추가", n -> {
            String host = Uri.parse(url).getHost();
            addDial(n.isEmpty() ? (host == null ? url : host) : n, url);
            return true;
        }).show();
    }

    static String shortTitle(String title, String url) {
        String t = title;
        if (t == null || t.trim().isEmpty()) t = Uri.parse(url).getHost();
        if (t == null) t = url;
        t = t.trim();
        return t.length() > 12 ? t.substring(0, 12) : t;
    }

    // ------------------------------------------------------------------ 공통 동작

    void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    void copy(String text) {
        ClipboardManager cb = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cb != null) {
            cb.setPrimaryClip(ClipData.newPlainText("link", text));
            toast("복사했어요");
        }
    }

    void share(String text) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(i, "공유"));
    }

    // ------------------------------------------------------------------ 백그라운드 재생 (자세한 일은 PlaybackHelper)

    /** 페이지(page_hook.js)가 알려 준 재생 상태 */
    void onMediaState(boolean playing, String title) {
        mediaPlaying = playing;
        for (Feature f : features) f.onMediaState(playing);
        playback.onMediaState(title);
    }

    /** 앱에서 소리가 나기 시작함/멈춤 (AudioWatch — page_hook이 못 보는 iframe 영상 등) */
    void onAppAudio(boolean playing) {
        playback.update();
    }

    /** 백그라운드 재생 대상인지: 페이지 신호 또는 앱 소리 */
    boolean bgAudible() {
        return mediaPlaying || audio.playing();
    }

    static final String TAG = "MyBrowser";

    /** 재생 알림 서비스에 보내기 (ReadAloud·PlaybackHelper가 부름) */
    void sendPlayback(Intent i) {
        playback.send(i);
    }

    void stopPlaybackService() {
        playback.stop();
    }

    /** 백그라운드 재생 알림을 못 띄움 → 한 번만 알림 (PlaybackService에서도 부름) */
    static void playbackProblem(String why) {
        PlaybackHelper.problem(why);
    }

    /** 알림창·잠금화면·이어폰 버튼에서 오는 명령 */
    static void mediaControl(String cmd) {
        MainActivity a = instance != null ? instance.get() : null;
        if (a == null || a.isDestroyed() || a.isFinishing()) return;
        a.runOnUiThread(() -> {
            if (!a.isDestroyed() && !a.isFinishing() && a.web != null) a.playback.control(cmd);
        });
    }
}
