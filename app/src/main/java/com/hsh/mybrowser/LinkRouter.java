package com.hsh.mybrowser;

import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.net.URISyntaxException;
import java.util.Locale;

/** 링크 처리: 앱 연결(intent)·SNS 앱 강제 이동 막기, 다운로드(영상 파일은 브라우저에서 보기) */
final class LinkRouter implements Feature {
    final MainActivity a;

    LinkRouter(MainActivity a) {
        this.a = a;
    }

    static final String[] VIDEO_EXT = {
            ".mp4", ".m4v", ".webm", ".mkv", ".mov", ".avi", ".3gp", ".m3u8", ".flv", ".wmv"
    };


    // ------------------------------------------------------------------ 링크 처리

    static final String[] SNS_HOSTS = {"instagram.com", "facebook.com", "threads.net",
            "threads.com", "tiktok.com", "twitter.com", "x.com", "pinterest.com", "pinterest.co.kr",
            "reddit.com", "linkedin.com"};
    long lastAppBlockToast = 0;

    static boolean isSnsHost(String url) {
        String h = host(url);
        if (h == null) return false;
        for (String d : SNS_HOSTS) if (h.equals(d) || h.endsWith("." + d)) return true;
        return false;
    }

    /**
     * SNS 앱으로 넘기려는 링크인지 (틱톡 snssdk1233:// · tiktok:// · musically://, 인스타 instagram://,
     * 스레드 barcelona:// · threads://, intent:// 안의 패키지). 페이지가 스스로 앱을 열려 할 때 막는 데 쓴다.
     */
    static boolean isSnsAppLink(String url) {
        return Pure.isSnsAppLink(url);
    }

    /** 인스타그램 페이지인지 (주소창 옆 전체화면 버튼을 늘 보여 줌) */
    static boolean isInstagram(String url) {
        String h = host(url);
        if (h == null) return false;
        return h.equals("instagram.com") || h.endsWith(".instagram.com");
    }

    /** 유튜브 페이지인지 (youtube.com, m.youtube.com, youtu.be …) */
    static boolean isYouTube(String url) {
        String h = host(url);
        return h != null && (h.equals("youtube.com") || h.endsWith(".youtube.com") || h.equals("youtu.be"));
    }

    /** 주소의 호스트 (소문자, 없으면 null) */
    static String host(String url) {
        if (url == null) return null;
        String h = Uri.parse(url).getHost();
        return h == null ? null : h.toLowerCase(Locale.ROOT);
    }

    /** 다른 앱이 보낸 주소를 열어도 되는지: http/https만 */
    static boolean isWebUri(Uri u) {
        if (u == null || u.getScheme() == null) return false;
        String sc = u.getScheme().toLowerCase(Locale.ROOT);
        return sc.equals("http") || sc.equals("https");
    }

    /** file: 주소 (앱 안 홈 화면 등 — handleUrl이 따로 처리) */
    static boolean isFileOrAsset(String url) {
        return url != null && url.toLowerCase(Locale.ROOT).startsWith("file:");
    }

    /** 안드로이드 없이 확인하는 부분 (tests/LinkRouterCheck.java) */
    static final class Pure {
        /** 웹 화면을 만진 뒤 이 시간 안이면 다른 앱 열기를 사용자가 누른 것으로 봄 (결제·로그인 리다이렉트) */
        static final long GESTURE_WINDOW_MS = 10_000;

        static boolean recentTouch(long lastTouch, long now) {
            return lastTouch > 0 && now >= lastTouch && now - lastTouch <= GESTURE_WINDOW_MS;
        }

        /** SNS 앱 스킴 앞자리 — snssdk1233·snssdk1128 같은 숫자가 붙어도 잡게 startsWith로 비교 */
        static final String[] SNS_SCHEMES = {"snssdk", "tiktok", "musically", "instagram",
                "barcelona", "threads"};
        /** intent:// 주소 안에 들어오는 SNS 앱 패키지 이름 조각 */
        static final String[] SNS_PACKAGES = {"com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
                "com.instagram.android", "com.burbn.instagram", "com.twitter.android",
                "com.facebook.katana", "com.facebook.orca"};

        /** 주소의 스킴(소문자). intent:이면 안쪽 scheme= 값을 본다. 없으면 "". */
        static String schemeOf(String url) {
            if (url == null) return "";
            String u = url.trim().toLowerCase(java.util.Locale.ROOT);
            if (u.startsWith("intent:")) {
                String inner = u.substring("intent:".length());
                int at = inner.indexOf("scheme=");
                if (at >= 0) {
                    String rest = inner.substring(at + "scheme=".length());
                    int end = rest.length();
                    int a = rest.indexOf(';');
                    int b = rest.indexOf('&');
                    int c = rest.indexOf('#');
                    if (a >= 0 && a < end) end = a;
                    if (b >= 0 && b < end) end = b;
                    if (c >= 0 && c < end) end = c;
                    return rest.substring(0, end).trim();
                }
                while (inner.startsWith("//")) inner = inner.substring(2);
                int colon = inner.indexOf(':');
                if (colon > 0) return inner.substring(0, colon);
                int slash = inner.indexOf('/');
                return slash > 0 ? inner.substring(0, slash) : inner;
            }
            int colon = u.indexOf(':');
            return colon > 0 ? u.substring(0, colon) : "";
        }

        /**
         * SNS 앱으로 넘기려는 링크인지 — 스킴(snssdk1233·tiktok·instagram·barcelona …)이나
         * intent에 담긴 패키지로 본다. http(s) 주소는 아님.
         */
        static boolean isSnsAppLink(String url) {
            String u = url == null ? "" : url.trim().toLowerCase(java.util.Locale.ROOT);
            if (u.isEmpty()) return false;
            String sc = schemeOf(u);
            for (String s : SNS_SCHEMES) if (sc.startsWith(s)) return true;
            for (String p : SNS_PACKAGES) if (u.contains(p)) return true;
            return false;
        }

        // ---------------------------------------------------------- 다운로드 확인 카드 (2.0.44)

        /** 앱 설치 파일(APK·분할 APK)인지 — 이름이나 MIME으로 */
        static boolean isApk(String name, String mime) {
            String n = name == null ? "" : name.trim().toLowerCase(java.util.Locale.ROOT);
            String m = mime == null ? "" : mime.trim().toLowerCase(java.util.Locale.ROOT);
            return n.endsWith(".apk") || n.endsWith(".apks") || n.endsWith(".xapk")
                    || m.equals("application/vnd.android.package-archive");
        }

        /** 파일 크기 글 (서버가 크기를 안 알려 주면 0 이하 → "알 수 없음") */
        static String sizeText(long len) {
            if (len <= 0) return "알 수 없음";
            if (len < 1024) return len + "바이트";
            if (len < 1024L * 1024) return Math.max(1, Math.round(len / 1024.0)) + "KB";
            if (len < 1024L * 1024 * 1024) return oneDecimal(len / (1024.0 * 1024)) + "MB";
            return oneDecimal(len / (1024.0 * 1024 * 1024)) + "GB";
        }

        private static String oneDecimal(double v) {
            long t = Math.round(v * 10);
            return (t / 10) + "." + (t % 10);
        }

        static String dlTitle(boolean apk) {
            return apk ? "앱 설치 파일을 받을까요?" : "파일을 받을까요?";
        }

        /** 카드 본문: 파일 이름 · 크기 · 보낸 곳 (+ APK면 경고) */
        static String dlMessage(String name, String host, long len, boolean apk) {
            String from = host == null || host.trim().isEmpty() ? "이 페이지" : host.trim();
            String msg = "파일: " + (name == null || name.isEmpty() ? "(이름 없음)" : name)
                    + "\n크기: " + sizeText(len)
                    + "\n보낸 곳: " + from;
            if (apk) {
                msg += "\n\n⚠ 휴대폰에 설치하는 앱 파일이에요. 직접 받으려던 게 아니거나 믿을 수 있는 곳이 아니면 받지 마세요.";
            }
            return msg;
        }
    }

    private android.app.AlertDialog appAsk;
    /** 다운로드 확인 카드 (한 번에 하나만 — 2.0.44) */
    private Dialog dlAsk;

    @Override
    public void onDestroy() {
        if (appAsk != null && appAsk.isShowing()) appAsk.dismiss();
        appAsk = null;
        if (dlAsk != null && dlAsk.isShowing()) dlAsk.dismiss();
        dlAsk = null;
    }

    /** 사용자가 누르지 않았는데 페이지가 다른 앱을 열려고 함 → 물어봄 (창이 이미 떠 있으면 새로 안 띄움) */
    void askAppJump(String url) {
        if (appAsk != null && appAsk.isShowing()) return;
        String sc = Uri.parse(url).getScheme();
        appAsk = new android.app.AlertDialog.Builder(a)
                .setTitle("다른 앱 열기")
                .setMessage("이 페이지가 다른 앱(" + (sc == null ? "?" : sc) + ")을 열려고 해요. 열까요?")
                .setPositiveButton("열기", (d, w) -> handleUrl(url))
                .setNegativeButton("취소", null)
                .show();
    }

    static boolean isAppLink(String url) {
        String sc = Uri.parse(url).getScheme();
        if (sc == null) return false;
        sc = sc.toLowerCase(Locale.ROOT);
        return !(sc.equals("http") || sc.equals("https") || sc.equals("file") || sc.equals("about")
                || sc.equals("data") || sc.equals("blob") || sc.equals("javascript"));
    }

    void blockAppJump(String url, String pageUrl) {
        if (url.startsWith("intent:")) {
            try {
                Intent i = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                String fb = i.getStringExtra("browser_fallback_url");
                if (fb != null && fb.startsWith("http") && !fb.equals(pageUrl) && !isAppLink(fb)) {
                    a.web.loadUrl(fb);
                    return;
                }
            } catch (URISyntaxException ignored) {
            }
        }
        long now = System.currentTimeMillis();
        if (now - lastAppBlockToast > 8000) {
            lastAppBlockToast = now;
            a.toast("앱으로 넘어가지 않고 여기서 계속 볼게요");
        }
    }

    boolean handleUrl(String url) {
        Uri uri = Uri.parse(url);
        String scheme = uri.getScheme();
        if (scheme == null) return false;
        scheme = scheme.toLowerCase(Locale.ROOT);

        if (scheme.equals("http") || scheme.equals("https")) {
            return false;
        }
        if (scheme.equals("file")) {
            return !url.startsWith("file:///android_asset/");
        }
        if (scheme.equals("about") || scheme.equals("data") || scheme.equals("blob")
                || scheme.equals("javascript")) {
            return false;
        }
        if (scheme.equals("intent")) {
            try {
                Intent i = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                i.addCategory(Intent.CATEGORY_BROWSABLE);
                i.setComponent(null);
                i.setSelector(null);
                try {
                    a.startActivity(i);
                } catch (ActivityNotFoundException e) {
                    String fallback = i.getStringExtra("browser_fallback_url");
                    if (fallback != null && (fallback.startsWith("http://") || fallback.startsWith("https://"))) {
                        a.web.loadUrl(fallback);
                    } else if (i.getPackage() != null) {
                        try {
                            a.startActivity(new Intent(Intent.ACTION_VIEW,
                                    Uri.parse("market://details?id=" + Uri.encode(i.getPackage()))));
                        } catch (ActivityNotFoundException e2) {
                            a.toast("이 링크를 열 수 있는 앱이 없어요");
                        }
                    }
                }
            } catch (URISyntaxException ignored) {
            }
            return true;
        }
        // tel:, mailto:, market:, 카카오톡·카드사 앱 등
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, uri);
            i.addCategory(Intent.CATEGORY_BROWSABLE);
            a.startActivity(i);
        } catch (ActivityNotFoundException e) {
            a.toast("이 링크를 열 수 있는 앱이 없어요");
        }
        return true;
    }

    static boolean isVideoUrl(String url) {
        if (url == null) return false;
        String path = Uri.parse(url).getPath();
        if (path == null) return false;
        path = path.toLowerCase(Locale.ROOT);
        for (String ext : VIDEO_EXT) {
            if (path.endsWith(ext)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ 영상 파일 바로 보기

    /** 다운로드로만 받아지는 영상 파일을 브라우저 안 재생 화면으로 띄움 */
    void playInBrowser(String url) {
        String safe = url.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;");
        String html = "<!doctype html><html><head><meta name=viewport content='width=device-width'>"
                + "<title>영상</title></head><body style='margin:0;background:#000;display:flex;"
                + "align-items:center;justify-content:center;height:100vh'>"
                + "<video src=\"" + safe + "\" controls autoplay playsinline "
                + "style='max-width:100%;max-height:100%'></video></body></html>";
        a.web.loadDataWithBaseURL(url, html, "text/html", "utf-8", url);
    }

    // ------------------------------------------------------------------ 다운로드

    void onDownload(String url, String userAgent, String contentDisposition,
                            String mimetype, long contentLength) {
        boolean video = (mimetype != null && mimetype.startsWith("video/")) || isVideoUrl(url);
        if (video && url.startsWith("http")) {
            new AlertDialog.Builder(a)
                    .setTitle("동영상")
                    .setMessage(URLUtil.guessFileName(url, contentDisposition, mimetype))
                    .setPositiveButton("여기서 보기", (d, w) -> playInBrowser(url))
                    .setNeutralButton("다운로드", (d, w) ->
                            download(url, userAgent, contentDisposition, mimetype))
                    .setNegativeButton("취소", null)
                    .show();
            return;
        }
        // 영상이 아닌 파일은 묻지 않고 받던 것을 확인 카드로 (2.0.44) — 페이지가 혼자 다운로드 폴더에 파일(APK 등)을 넣지 못하게
        askDownload(url, userAgent, contentDisposition, mimetype, contentLength);
    }

    /** 다운로드 확인 카드: 파일 이름·크기·보낸 곳, APK면 경고. [취소]·바깥 터치·뒤로 가기는 받지 않음 */
    void askDownload(String url, String userAgent, String contentDisposition, String mimetype, long contentLength) {
        if (a.isFinishing() || a.isDestroyed()) return;
        if (dlAsk != null && dlAsk.isShowing()) {
            a.toast("다운로드 확인 창이 이미 떠 있어요");
            return;
        }
        String name = URLUtil.guessFileName(url, contentDisposition, mimetype);
        boolean apk = Pure.isApk(name, mimetype);
        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, Pure.dlTitle(apk), 17));
        LinearLayout body = SheetUi.body(a);
        body.addView(SheetUi.askText(a, Pure.dlMessage(name, host(url), contentLength, apk)),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView sv = SheetUi.scroll(a, body);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = a.dp(12);
        card.addView(sv, slp);

        final Dialog dlg = SheetUi.cardDialog(a, card);
        LinearLayout row = SheetUi.buttons(a, "취소", v -> dlg.dismiss(), "받기", a.accent(), a.onAccent(), v -> {
            dlg.dismiss();
            download(url, userAgent, contentDisposition, mimetype);
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = a.dp(16);
        card.addView(row, rlp);
        dlg.setOnDismissListener(x -> {
            if (dlAsk == dlg) dlAsk = null;
        });
        dlAsk = dlg;
        dlg.show();
    }

    void download(String url, String userAgent, String contentDisposition, String mimetype) {
        try {
            String name = URLUtil.guessFileName(url, contentDisposition, mimetype);
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            if (mimetype != null) req.setMimeType(mimetype);
            if (userAgent != null) req.addRequestHeader("User-Agent", userAgent);
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) req.addRequestHeader("Cookie", cookie);
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            DownloadManager dm = (DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);
            dm.enqueue(req);
            a.toast(name + " 다운로드를 시작해요");
        } catch (Exception e) {
            a.toast("이 파일은 다운로드할 수 없어요");
        }
    }
}
