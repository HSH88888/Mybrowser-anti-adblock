package com.hsh.mybrowser;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.view.ActionMode;
import android.view.ContextMenu;
import android.view.Menu;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JsResult;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.io.ByteArrayInputStream;
import java.util.Map;

/**
 * 웹 화면 — WebView 설정·클라이언트(Client·Chrome)·페이지가 바뀔 때의 알림,
 * 페이지 안 길게 누르기 메뉴·글자 선택 메뉴, 백그라운드 재생을 위한 BgWebView.
 *
 * <p>기능 도우미가 아니다 (Feature 알림을 받지 않음 — MainActivity가 직접 부름).
 * 페이지 알림은 기능들에게 그대로 넘긴다 (`features` 목록 순서대로) — 여기에 도우미를 직접 끼워 넣지 말 것.
 */
final class BrowserWebView {

    final MainActivity a;

    /** 웹 화면을 마지막으로 만진 시각 (다른 앱 열기를 '사용자가 누른 것'으로 볼지 정할 때) */
    volatile long lastWebTouch = 0;
    /** 지금 페이지의 파비콘 (1.0.88 더보기 카드 머리) — onReceivedIcon·페이지 시작이 채우고, 없으면 getFavicon */
    volatile Bitmap favicon;

    BrowserWebView(MainActivity a) {
        this.a = a;
    }

    /** 웹 화면 객체 (BrowserBars.build가 화면 가운데에 넣고, setup이 설정을 입힌다) */
    WebView newWebView() {
        return new BgWebView(a);
    }

    void setup() {
        WebSettings s = a.web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false); // 자동 팝업 차단
        s.setSupportMultipleWindows(false);                 // 새 창 링크는 같은 화면에서 열기
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        // 영상 자동재생 허용 (기본값은 '터치해야 재생'이라 인스타그램 피드 영상이 어떤 건 되고 어떤 건 안 됐음)
        s.setMediaPlaybackRequiresUserGesture(false);
        // 웹 지도(GPS) 위치 — 페이지가 요청하면 Chrome.onGeolocationPermissionsShowPrompt → GeoPermission.
        // 기본값도 true지만, 지도 사이트의 '현재 위치'가 동작하도록 명시해 둔다 (1.0.94)
        s.setGeolocationEnabled(true);
        // 휴대폰 글꼴 크기 설정이 웹페이지에 그대로 적용되면 유튜브처럼 칸 높이가 고정된 사이트에서
        // 글자가 잘리므로, 앱의 '글자 크기' 설정(기본 100%)을 따름. 사이트별 값은 주소가 바뀔 때 SiteTextZoom.apply
        s.setTextZoom(Prefs.textZoom(a.prefs));

        // 웹뷰 표시(; wv)를 빼서 일반 크롬처럼 보이게 함
        a.defaultUA = s.getUserAgentString()
                .replace("; wv)", ")")
                .replaceAll("Version/\\d+(\\.\\d+)* ", "");
        applyUserAgent();

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(a.web, true);

        a.web.addJavascriptInterface(new Bridge(a), "MyBrowser");
        a.web.setWebViewClient(new Client());
        a.web.setWebChromeClient(new Chrome());
        a.web.setDownloadListener(a.links::onDownload);
        a.registerForContextMenu(a.web);
        // 홈에서는 길게 누르기 메뉴를 띄우지 않는다 (1.0.93) — 판단은 BgWebView.showContextMenu와
        // onCreateContextMenu가 HomePress로 한다. 여기에 setOnLongClickListener를 달면 false를 돌려도
        // 웹뷰 기본 동작(메뉴·이미지 끌기)이 그대로 이어지고, true를 돌려 주면 페이지로 취소(cancel)가
        // 가서 타일 끌기가 끊긴다 — 둘 다 답이 아니라서 리스너는 달지 않는다.
    }

    /**
     * 더보기 카드 머리에 쓸 파비콘. 페이지가 알려 주지 않았으면 WebView가 들고 있는 것을 쓴다.
     * (없으면 카드가 첫 글자 알약을 그린다 — BrowserMenu.headerIcon)
     */
    Bitmap favicon() {
        Bitmap b = favicon;
        if (b == null && a.web != null) {
            try {
                b = a.web.getFavicon();
            } catch (RuntimeException ignored) {
            }
        }
        return b;
    }

    void applyUserAgent() {
        boolean desktop = Prefs.desktop(a.prefs);
        WebSettings s = a.web.getSettings();
        s.setUserAgentString(desktop ? MainActivity.DESKTOP_UA : a.defaultUA);
    }

    // ------------------------------------------------------------------ 페이지 알림 (기능들에게 넘김)

    void onPageStarted(String url) {
        a.currentUrl = url;
        a.mediaPlaying = false;
        for (Feature f : a.features) f.onUrlChanged(url);   // 사이트별 글자 크기·⛶ 버튼·자동 스크롤 등
        for (Feature f : a.features) f.onPageStarted(url);  // 막은 광고 개수 0부터 등
        if (!a.reader.ttsActive()) a.stopPlaybackService();
        a.bars.updateUrlBar(url);
        a.bars.updateNav();
        a.progress.setVisibility(View.VISIBLE);
    }

    void onPageFinished(WebView view, String url) {
        if (a.pendingNaverAi && url != null && url.contains("search.naver.com")) {
            a.pendingNaverAi = false;
            a.ui.postDelayed(() -> a.web.evaluateJavascript(Js.NAVER_AI_TAB, v -> {
                if (v == null || v.equals("\"\"") || v.equals("null")) {
                    a.toast("네이버 AI탭을 찾지 못해 일반 검색 결과를 보여드려요");
                }
            }), 300);
        }
        a.progress.setVisibility(View.INVISIBLE);
        a.bars.updateNav();
        a.injectScripts(view);
        for (Feature f : a.features) f.onPageFinished(url); // 번역 밑줄·자동 스크롤·쇼츠 자동 넘김 다시 넣기 등
        if (MainActivity.isHome(url)) {
            // 복원·캐시로 페이지가 되살아나 onPageStarted가 안 왔어도 홈 주소를 맞춘다 (1.0.113)
            a.currentUrl = url;
            // 홈 스크립트가 페이지를 그릴 때 currentUrl이 아직 ""여서 바로가기를 놓쳤어도 바로 채운다
            // (이미 타일이 그려졌으면 다시 그리지 않는다 — 끌기·편집 중 화면을 건드리지 않게)
            view.evaluateJavascript(HomeRestore.REDRAW_JS, null);
            a.bars.scrollHomeToTop();
        }
        CookieManager.getInstance().flush();
    }

    void doUpdateVisitedHistory(String url) {
        a.currentUrl = url;
        for (Feature f : a.features) f.onUrlChanged(url); // 유튜브·인스타그램은 주소만 바뀌므로 여기서도
        a.bars.updateUrlBar(url);
        a.bars.updateNav();
    }

    class Client extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            String u = request.getUrl().toString();
            String page = view.getUrl();
            // SNS(틱톡·인스타·스레드)는 페이지가 스스로 앱을 열려 해도 막고 브라우저에서 계속 보여 줌 (1.0.90).
            // - 홈의 바로가기를 누른 직후에는 page가 아직 home.html이라 SNS 호스트를 알 수 없으므로 a.currentUrl도 본다
            // - u 자체가 틱톡 앱 스킴(snssdk1233://·tiktok://)이면 어느 페이지에서든 앱으로 넘기지 않는다
            //   (intent:// 이고 browser_fallback_url이 있으면 그 주소로 이동 — LinkRouter.blockAppJump)
            // - 사용자가 '앱에서 열기'를 직접 누른 경우(hasGesture)는 그대로 앱을 엶
            if (!request.hasGesture() && LinkRouter.isAppLink(u)
                    && (LinkRouter.isSnsHost(page) || LinkRouter.isSnsHost(a.currentUrl)
                        || LinkRouter.isSnsAppLink(u))) {
                a.links.blockAppJump(u, page);
                return true;
            }
            // 다른 앱 열기(intent://·kakaotalk:// 등)는 사용자가 누른 경우만 바로 — 페이지가 혼자 앱을 띄우지 못하게.
            // 결제·카카오 로그인은 누른 뒤 페이지를 몇 번 거쳐(리다이렉트) 앱을 부르므로 웹 화면을 만진 뒤 10초까지는 누른 것으로 봄.
            // 단 홈 화면의 바로가기를 누른 것만으로는 유예를 주지 않는다 — 바로가기 한 번에 다른 앱이 열리면 안 됨.
            // 그 밖에는 "열까요?"를 물어봄 (LinkRouter.askAppJump)
            if (LinkRouter.isAppLink(u) && !LinkRouter.isFileOrAsset(u) && !request.hasGesture()
                    && (MainActivity.isHome(page)
                        || !LinkRouter.Pure.recentTouch(lastWebTouch, System.currentTimeMillis()))) {
                a.links.askAppJump(u);
                return true;
            }
            return a.links.handleUrl(u);
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap favicon) {
            BrowserWebView.this.favicon = favicon;   // 페이지가 이미 알고 있는 아이콘 (모르면 null → 다음에 onReceivedIcon)
            BrowserWebView.this.onPageStarted(url);
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            BrowserWebView.this.onPageFinished(view, url);
        }

        @Override
        public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
            BrowserWebView.this.doUpdateVisitedHistory(url);
        }

        /** 웹 화면 엔진이 죽음(메모리 부족·충돌) → 앱을 끄지 않고 화면을 다시 만들어 페이지를 다시 연다 (2.0.44) */
        @Override
        public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
            return RenderRecovery.onGone(a, view, detail);
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            // ⚠ 이 메서드는 웹뷰 IO 스레드(Chrome_IOThread)에서 불린다 (1.0.1 핫픽스).
            //   1.0.0은 여기서 view.getUrl()을 불러 "A WebView method was called on thread 'Chrome_IOThread'"
            //   예외로 실행 직후 크래시했다 — 이 안에서는 WebView 인스턴스 메서드를 절대 부르지 않는다.
            //   (request.getUrl()·getRequestHeaders()·isForMainFrame()은 넘겨받은 요청 객체라 안전)
            if (request.isForMainFrame()) return null;
            Uri u = request.getUrl();
            String scheme = u.getScheme();
            if (!("http".equals(scheme) || "https".equals(scheme))) return null;
            String url = u.toString();
            String host = u.getHost();
            // 1.0.0 — host만 보지 않고 URL경로·리소스 종류·발생 페이지(referer)를 Brave adblock-rust에 넘긴다
            // 1.0.1 — 발생 페이지는 요청 헤더 Referer 우선, 없으면 UI 스레드가 갱신하는 volatile currentUrl
            Map<String, String> headers = request.getRequestHeaders();
            String page = AdBlock.Pure.referer(headers);
            if (page == null || page.isEmpty()) page = a.currentUrl;
            String type = AdBlock.Pure.requestType(headers, url);
            boolean blocked = false;
            WebResourceResponse ytSurrogate = null;   // 1.0.4 — 유튜브·doubleclick 서로게이트(200 OK) 응답
            String reason = "통과";
            if (a.adblockOn) {
                // 1.0.3 — 유튜브 자체 광고 경로·플레이어 ad.js (광고 차단이 켜져 있을 때만)
                // 1.0.4 — ad.js·ad_status.js·pagead/id 서로게이트(200 OK)를 adblock-rust 빈 text/plain 판정보다 먼저 돌려준다
                int ytKind = YtAdBlock.kind(url);
                if (ytKind == YtAdBlock.KIND_AD_SCRIPT) {
                    blocked = true;
                    ytSurrogate = YtAdBlock.stubScriptResponse();   // 하드 실패 대신 200 OK 빈 JS — 플레이어가 로드를 기다리다 깨지지 않게
                    reason = YtAdBlock.REASON_AD_SCRIPT;
                    a.adblock.blockedOnPage.incrementAndGet();
                    a.adblock.blockedTotal.incrementAndGet();
                } else if (ytKind == YtAdBlock.KIND_AD_STATUS) {
                    blocked = true;
                    ytSurrogate = YtAdBlock.surrogateResponse(ytKind);   // 1.0.4 — 200 OK window.google_ad_status = 1;
                    reason = YtAdBlock.REASON_AD_STATUS;
                    a.adblock.blockedOnPage.incrementAndGet();
                    a.adblock.blockedTotal.incrementAndGet();
                } else if (ytKind == YtAdBlock.KIND_PAGEAD_ID) {
                    blocked = true;
                    ytSurrogate = YtAdBlock.surrogateResponse(ytKind);   // 1.0.4 — 200 OK {}
                    reason = YtAdBlock.REASON_PAGEAD_ID;
                    a.adblock.blockedOnPage.incrementAndGet();
                    a.adblock.blockedTotal.incrementAndGet();
                } else if (ytKind == YtAdBlock.KIND_AD_PATH) {
                    blocked = true;
                    reason = YtAdBlock.REASON_AD_PATH + " · " + YtAdBlock.matchAdPath(url);
                    a.adblock.blockedOnPage.incrementAndGet();
                    a.adblock.blockedTotal.incrementAndGet();
                } else if (a.adblock.shouldBlock(url, page, type, host)) {
                    blocked = true;
                    reason = "규칙 일치";
                    a.adblock.blockedOnPage.incrementAndGet();
                    a.adblock.blockedTotal.incrementAndGet();
                }
            } else {
                reason = "광고 차단 꺼짐";
            }
            // 1.0.2 — 「광고 데이터 추출」용 최근 요청 기록 (IO 스레드 — WebView 메서드 없이 값만 넘긴다)
            AdDebugLog.record(blocked, type, url, host, page, reason);
            if (blocked) {
                // 1.0.3 — ad.js 는 빈 JS(200 OK)로 대체, 나머지는 기존처럼 빈 text/plain
                // 1.0.4 — 서로게이트(ad.js·ad_status.js·pagead/id)는 각자의 200 OK 본문으로
                if (ytSurrogate != null) return ytSurrogate;
                return new WebResourceResponse("text/plain", "utf-8",
                        new ByteArrayInputStream(new byte[0]));
            }
            return null;
        }
    }

    class Chrome extends WebChromeClient {
        /** 페이지 아이콘이 늦게 도착했을 때 (더보기 카드 머리) */
        @Override
        public void onReceivedIcon(WebView view, Bitmap icon) {
            favicon = icon;
        }

        /**
         * 페이지가 띄우는 alert — 시스템 AlertDialog 대신 앱의 둥근 카드로 (2.0.25 — 사용자 요청).
         * 엠엘비파크 같은 사이트의 안내 창이 폴드8 세로 화면에서 '확인' 버튼이 잘렸다.
         * 어느 쪽으로 닫혀도(버튼·바깥 터치·뒤로 가기) 페이지에 답을 한 번만 보내 멈추지 않게 한다.
         */
        @Override
        public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
            jsDialog(url, message, false, result);
            return true;
        }

        /** 페이지가 띄우는 confirm — 같은 둥근 카드에 [취소] [확인] */
        @Override
        public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
            jsDialog(url, message, true, result);
            return true;
        }

        /** 페이지가 마이크를 달라고 할 때 (음성 검색 등) */
        @Override
        public void onPermissionRequest(android.webkit.PermissionRequest request) {
            a.mic.onRequest(request);
        }

        /**
         * 페이지가 그 요청을 취소했을 때(다른 곳으로 이동 등) — 그 요청만 정리한다 (1.0.129).
         * 이걸 받지 않으면 기다리던 안내 창·안드로이드 권한 창이 남아 엉뚱한 페이지에 답할 수 있었다.
         */
        @Override
        public void onPermissionRequestCanceled(android.webkit.PermissionRequest request) {
            a.mic.onCanceled(request);
        }

        /**
         * 페이지가 현재 위치를 달라고 할 때 (네이버·구글 지도 등, 1.0.94).
         * 웹뷰는 이 함수를 비워 두면 거절하므로 반드시 GeoPermission으로 넘긴다.
         */
        @Override
        public void onGeolocationPermissionsShowPrompt(String origin,
                                                      android.webkit.GeolocationPermissions.Callback callback) {
            a.geo.onPrompt(origin, callback);
        }

        @Override
        public void onGeolocationPermissionsHidePrompt() {
            a.runOnUiThread(a.geo::reset);
        }

        @Override
        public void onProgressChanged(WebView view, int newProgress) {
            a.progress.setProgress(newProgress);
            a.progress.setVisibility(newProgress < 100 ? View.VISIBLE : View.INVISIBLE);
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback callback) {
            a.video.showCustomView(view, callback); // 끝에 onVideoUiChanged 알림
        }

        @Override
        public void onHideCustomView() {
            a.video.exitFullscreen();
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback,
                                         FileChooserParams params) {
            if (a.fileCallback != null) a.fileCallback.onReceiveValue(null);
            a.fileCallback = callback;
            try {
                a.startActivityForResult(params.createIntent(), MainActivity.REQ_FILE);
            } catch (ActivityNotFoundException e) {
                a.fileCallback = null;
                return false;
            }
            return true;
        }
    }

    /**
     * 웹뷰는 앱이 가려지면(홈으로 나가기·화면 끄기) 스스로 영상을 멈춘다.
     * 백그라운드 재생 중에는 '아직 화면에 보이는 중'이라고 알려서 재생을 계속하게 한다.
     */
    class BgWebView extends WebView {
        BgWebView(Context c) {
            super(c);
        }

        /**
         * 홈에서는 길게 누르기 메뉴를 열지 않는다 (1.0.93).
         * false를 돌려 주면 웹뷰가 자기 메뉴(구글 렌즈·이미지 저장·주소 복사·크게 보기)를 띄우지 않고,
         * 페이지 안 JS(타일 끌기)가 계속 손가락을 받는다.
         */
        @Override
        public boolean showContextMenu() {
            if (homePressBlocked()) return false;
            return super.showContextMenu();
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            int m = ev.getActionMasked();
            if (m == MotionEvent.ACTION_DOWN || m == MotionEvent.ACTION_UP) lastWebTouch = System.currentTimeMillis();
            // 1.0.122 (제보 45578): ⛶ 상·하단 막대 제스처는 웹뷰의 OnTouchListener에만 맡기지 않는다.
            // 유튜브처럼 웹뷰 안에 영상 SurfaceView 같은 자식이 붙은 페이지에서는 DOWN을 자식이 가져가
            // OnTouchListener로 MOVE가 오지 않아, 페이지를 아래로 끌어도 앱 메뉴가 안 내려왔다.
            // dispatchTouchEvent는 DOWN·MOVE·UP을 빠짐없이 받으므로 여기서 먼저 넘긴다.
            a.fullscreenBar.onWebTouch(ev);
            // 가장자리 스와이프(EdgeSwipe, 1.0.96): 스와이프로 판정된 순간부터 웹뷰 대신 우리가 받는다.
            // GRAB = 첫 순간 — 웹뷰 안의 스크롤·길게 누르기를 끊게 취소를 보낸다 (DOWN은 늘 웹뷰가 받는다)
            int swipe = a.edgeSwipe.onTouch(ev);
            if (swipe != EdgeSwipe.PASS) {
                if (swipe == EdgeSwipe.GRAB) {
                    a.fullscreenBar.cancelTouch();   // 스와이프가 가져간 손가락 — 막대 제스처로 세지 않는다 (1.0.122)
                    MotionEvent cancel = MotionEvent.obtain(ev);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                }
                return true;
            }
            return super.dispatchTouchEvent(ev);
        }

        @Override
        protected void onWindowVisibilityChanged(int visibility) {
            if (visibility != View.VISIBLE && a.bgPlayOn && a.bgAudible()) {
                super.onWindowVisibilityChanged(View.VISIBLE);
                return;
            }
            super.onWindowVisibilityChanged(visibility);
        }
    }

    // ------------------------------------------------------------------ 페이지의 alert·confirm (2.0.25)

    /**
     * 페이지가 띄우는 `alert`·`confirm`을 앱의 **둥근 카드**(`SheetUi.cardDialog`)로 띄운다 (2.0.25 — 사용자 요청).
     *
     * <p>예전에는 시스템 `AlertDialog`가 떠서 폴드8 세로 화면(전면 344dp)에서 `확인` 버튼이 잘렸다
     * (엠엘비파크 등 커뮤니티의 안내·삭제 확인 창). 이제 앱의 다른 창과 같은 모양(제목 = 사이트 주소,
     * 긴 글은 카드 안에서 스크롤)으로 뜨고, 폭은 `SheetUi.cardWidth`(화면폭−32dp)라 어느 화면에서도 안 잘린다.
     *
     * <p><b>답은 반드시 한 번.</b> 버튼·바깥 터치·뒤로 가기 어느 쪽으로 닫혀도 `result`에 한 번 답한다
     * (두 번 답하면 페이지가 멈춘다). 닫기만 한 경우는 `cancel` — confirm은 false, alert는 그냥 닫힘이다.
     */
    private void jsDialog(String url, String message, boolean confirm, final JsResult result) {
        if (a.isFinishing() || a.isDestroyed()) {
            cancelJs(result);
            return;
        }
        String host = null;
        try {
            host = Uri.parse(url).getHost();
        } catch (RuntimeException ignored) {
        }
        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, host == null || host.isEmpty() ? "이 페이지" : host, 17));
        LinearLayout body = SheetUi.body(a);
        body.addView(SheetUi.askText(a, message == null ? "" : message),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView sv = SheetUi.scroll(a, body);   // 긴 안내는 카드 안에서 스크롤
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = a.dp(12);
        card.addView(sv, slp);

        final Dialog dlg = SheetUi.cardDialog(a, card);
        final boolean[] done = {false};
        View.OnClickListener no = v -> {
            answerJs(done, result, false);
            dlg.dismiss();
        };
        View.OnClickListener yes = v -> {
            answerJs(done, result, true);
            dlg.dismiss();
        };
        LinearLayout row;
        if (confirm) {
            row = SheetUi.buttons(a, "취소", no, "확인", a.accent(), a.onAccent(), yes);
        } else {
            row = new LinearLayout(a);
            row.addView(SheetUi.button(a, "확인", a.accent(), a.onAccent(), yes),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(SheetUi.BUTTON_H)));
        }
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = a.dp(16);
        card.addView(row, rlp);
        // 바깥 터치·뒤로 가기로 닫혀도 페이지가 멈추지 않게 답을 보낸다 (confirm이면 false = 취소)
        dlg.setOnDismissListener(x -> answerJs(done, result, false));
        dlg.show();
        SheetUi.capCard(a, card, sv);   // 화면 높이의 76%까지만 (넘으면 카드 안에서 스크롤)
    }

    /** 페이지에 답을 **한 번만** (두 번 답하면 IllegalStateException으로 페이지가 멈춘다) */
    private static void answerJs(boolean[] done, JsResult result, boolean ok) {
        if (done[0]) return;
        done[0] = true;
        try {
            if (ok) result.confirm();
            else result.cancel();
        } catch (RuntimeException ignored) {
        }
    }

    private static void cancelJs(JsResult result) {
        try {
            result.cancel();
        } catch (RuntimeException ignored) {
        }
    }

    // ------------------------------------------------------------------ 페이지 안 길게 누르기·글자 선택 메뉴

    /**
     * 홈(assets 화면)이면 길게 누르기 메뉴를 띄우지 않는다 (1.0.93) — 바로가기 타일을 꾹 눌러
     * 끌어 옮길 때 이미지·링크 메뉴가 끼어들지 않게. 두 번째 그물: 웹뷰가 메뉴를 직접 열어 버려도
     * 항목을 하나도 넣지 않는다 (`BgWebView.showContextMenu`의 첫 번째 그물과 같은 판단).
     */
    boolean homePressBlocked() {
        return HomePress.hidesLongPressMenu(a.web == null ? null : a.web.getUrl(), a.currentUrl);
    }

    void onCreateContextMenu(ContextMenu menu, View v) {
        if (homePressBlocked()) {
            menu.clear();
            return;
        }
        WebView.HitTestResult r = a.web.getHitTestResult();
        final String extra = r.getExtra();
        if (extra == null) return;
        int type = r.getType();
        if (type == WebView.HitTestResult.SRC_ANCHOR_TYPE) {
            menu.setHeaderTitle(extra);
            menu.add("링크 복사").setOnMenuItemClickListener(i -> {
                a.copy(extra);
                return true;
            });
            menu.add("링크 공유").setOnMenuItemClickListener(i -> {
                a.share(extra);
                return true;
            });
            menu.add("홈 화면에 바로가기 추가").setOnMenuItemClickListener(i -> {
                a.askAddDial(extra, MainActivity.shortTitle(null, extra));
                return true;
            });
        } else if (type == WebView.HitTestResult.IMAGE_TYPE
                || type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) {
            menu.setHeaderTitle("이미지");
            a.imageSearch.addMenuItem(menu, extra); // 🔍 구글 렌즈로 검색 (맨 위)
            menu.add("이미지 저장").setOnMenuItemClickListener(i -> {
                if (extra.startsWith("http")) {
                    a.links.download(extra, a.web.getSettings().getUserAgentString(), null, null);
                } else {
                    a.toast("이 이미지는 저장할 수 없어요");
                }
                return true;
            });
            menu.add("이미지 주소 복사").setOnMenuItemClickListener(i -> {
                a.copy(extra);
                return true;
            });
            menu.add("이미지만 크게 보기").setOnMenuItemClickListener(i -> {
                a.web.loadUrl(extra);
                return true;
            });
        }
    }

    /** 글자를 길게 눌러 선택하면 나오는 메뉴에 '읽어주기' 추가 */
    void onActionModeStarted(ActionMode mode) {
        Menu m = mode.getMenu();
        if (m != null && m.findItem(ReadAloud.MENU_READ_SELECTION) == null) {
            m.add(Menu.NONE, ReadAloud.MENU_READ_SELECTION, 0, "🔊 읽어주기").setOnMenuItemClickListener(item -> {
                a.reader.evalText(Js.SELECTION, text -> {
                    mode.finish();
                    if (!text.trim().isEmpty()) a.reader.startReading(text, "선택한 글");
                });
                return true;
            });
        }
        if (m != null && m.findItem(Translate.MENU_TRANSLATE_SELECTION) == null) {
            m.add(Menu.NONE, Translate.MENU_TRANSLATE_SELECTION, 0, "文 AI 번역").setOnMenuItemClickListener(item -> {
                a.reader.evalText(Js.SELECTION, text -> {
                    mode.finish();
                    if (!text.trim().isEmpty()) a.translator.ask(text, null);
                });
                return true;
            });
        }
        if (m != null && m.findItem(AiAsk.MENU_ASK_SELECTION) == null) {
            m.add(Menu.NONE, AiAsk.MENU_ASK_SELECTION, 0, "🤖 AI에게 묻기").setOnMenuItemClickListener(item -> {
                a.reader.evalText(Js.SELECTION, text -> {
                    mode.finish();
                    if (!text.trim().isEmpty()) a.aiAsk.ask(text);
                });
                return true;
            });
        }
    }
}
