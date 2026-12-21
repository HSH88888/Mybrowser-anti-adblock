package com.hsh.mybrowser;

import android.app.DownloadManager;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;

/**
 * 더보기 카드 맨 아래 **버전 줄 `[업데이트 확인]`** (2.0.85, 사용자 스크린샷) —
 * `HSH88888/update-list`의 `versions.json`에서 이 앱 항목을 읽어 지금 설치본과 견주고,
 * 새 버전이 있으면 변경사항 카드와 `[다운로드]`를 보여 준다.
 *
 * <ul>
 *   <li><b>주소</b>: {@link #URL} — 다른 앱들(MyBrowser Upscaling·AI 원탁·FocusPhone)과 같은 공개 목록.
 *       이 앱 항목은 `id = "mybrowser-anti-adblock"`(패키지 `com.hsh.mybrowser.adblock`) —
 *       `findApp`은 id 우선, 없으면 패키지명으로도 찾는다.</li>
 *   <li><b>조회</b>: {@link #check()}가 백그라운드 스레드에서 `HttpURLConnection`으로 읽는다(화면 스레드에서 인터넷을 기다리지 않음).
 *       외부 라이브러리 없음 — `org.json.JSONObject`만.</li>
 *   <li><b>결과</b>: 최신이면 토스트 `최신 버전입니다 (2.0.85-ag)`, 새 버전이면 둥근 카드
 *       (`SheetUi.cardDialog`)에 새 버전·`notes`·`[닫기]`/`[다운로드]`. 다운로드는 시스템 `DownloadManager`로
 *       공용 Downloads 폴더에 `MyBrowser-Anti-&lt;버전&gt;.apk`를 받고(알림을 누르면 설치 화면), DownloadManager를 못 쓰면
 *       브라우저로 `apk_url`을 여는 폴백. 오프라인·오류는 `확인하지 못했어요 — …` 토스트로 안내한다(크래시 없음).
 *       manifest에 FileProvider·REQUEST_INSTALL_PACKAGES가 없어(확인) 앱이 직접 설치 인텐트를 띄우지 않고
 *       이미 있던 `LinkRouter` 다운로드와 같은 시스템 DownloadManager 길을 쓴다.</li>
 *   <li><b>순수 계산</b>: {@link Pure}는 안드로이드·org.json 없이 돈다 — `tests/UpdateCheckerCheck.java`가 확인.</li>
 * </ul>
 * Feature가 아니다 — BrowserMenu가 들고 쓰며(MainActivity 0줄), 버전 줄을 누르면 더보기 카드를 닫고 시작한다.
 */
final class UpdateChecker {
    /** 공개 업데이트 목록 (다른 앱들의 UpdateChecker와 같은 주소) */
    static final String URL = "https://raw.githubusercontent.com/HSH88888/update-list/main/versions.json";
    /** versions.json 의 이 앱 키 */
    static final String APP_ID = "mybrowser-anti-adblock";
    /** 이 앱 패키지 — id가 바뀌어도 패키지명으로 찾을 수 있게 */
    static final String PACKAGE = "com.hsh.mybrowser.adblock";
    static final int CONNECT_TIMEOUT_MS = 5000;
    static final int READ_TIMEOUT_MS = 6000;
    static final String APK_MIME = "application/vnd.android.package-archive";

    private final MainActivity a;
    private boolean checking;
    private Dialog dialog;

    UpdateChecker(MainActivity a) {
        this.a = a;
    }

    /** 결과 카드가 떠 있는지 (BrowserMenu.isOpen·뒤로 가기 판단) */
    boolean isShowing() {
        return dialog != null && dialog.isShowing();
    }

    /** 떠 있는 결과 카드 닫기 */
    void close() {
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        dialog = null;
    }

    /**
     * 버전 줄을 누르면 — 백그라운드 스레드에서 versions.json 을 읽어 지금 설치본과 견주고
     * 화면 스레드(`a.ui.post`)로 결과를 넘긴다.
     */
    void check() {
        if (checking) {
            a.toast("업데이트 확인 중이에요…");
            return;
        }
        checking = true;
        final String localVer = versionName();
        final int localCode = versionCode();
        a.toast("업데이트 확인 중…");
        Thread t = new Thread(() -> {
            Result r;
            try {
                r = parse(fetch(URL), localCode, localVer);
            } catch (Exception e) {
                r = Result.error("확인하지 못했어요 — " + Pure.reason(e));
            }
            final Result out = r;
            a.ui.post(() -> {
                checking = false;
                if (a.isFinishing() || a.isDestroyed()) return;
                show(out);
            });
        }, "update-check");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ 읽기·견주기

    /** versions.json 내려받기 (순수 Java HttpURLConnection) */
    private static String fetch(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(CONNECT_TIMEOUT_MS);
        c.setReadTimeout(READ_TIMEOUT_MS);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "MyBrowserAnti");
        try {
            int code = c.getResponseCode();
            if (code < 200 || code > 299) throw new IOException("HTTP " + code);
            try (InputStream in = c.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } finally {
            c.disconnect();
        }
    }

    /**
     * versions.json → 이 앱 항목을 찾아 지금 버전과 견준다.
     * 견주는 규칙은 {@link Pure#isNewer}(version_code 우선, 없거나 같으면 버전 문자열).
     */
    static Result parse(String text, int localCode, String localVer) throws Exception {
        JSONObject root = new JSONObject(text);
        JSONArray apps = root.optJSONArray("apps");
        if (apps == null) return Result.error("확인하지 못했어요 — 업데이트 목록에 앱 정보가 없어요");
        JSONObject app = findApp(apps);
        if (app == null) return Result.error("확인하지 못했어요 — 업데이트 목록에서 이 앱을 찾지 못했어요");
        String latest = app.optString("latest_version", "").trim();
        int code = app.optInt("version_code", 0);
        String notes = app.optString("notes", "").trim();
        String apk = app.optString("apk_url", "").trim();
        String release = app.optString("release_url", "").trim();
        if (Pure.isNewer(code, localCode, latest, localVer)) {
            return Result.newer(latest, localVer, notes, apk, release);
        }
        return Result.latest(latest.isEmpty() ? localVer : latest, localVer);
    }

    /** apps[] 에서 이 앱을 찾는다 — 키 `id = "mybrowser-anti-adblock"` 우선, 패키지명도 받는다 (광고 차단판 전용) */
    static JSONObject findApp(JSONArray apps) {
        JSONObject byPackage = null;
        for (int i = 0; i < apps.length(); i++) {
            JSONObject o = apps.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id", "");
            if (APP_ID.equals(id)) return o;
            if (byPackage == null && PACKAGE.equals(o.optString("package", ""))) byPackage = o;
        }
        return byPackage;
    }

    /** 설치된 APK의 versionName ("1.0.0", app/build.gradle) */
    @SuppressWarnings("deprecation")
    private String versionName() {
        try {
            PackageInfo pi = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            return pi.versionName == null ? "?" : pi.versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    /** 설치된 APK의 versionCode (= 빌드 번호) */
    @SuppressWarnings("deprecation")
    private int versionCode() {
        try {
            PackageInfo pi = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) return (int) pi.getLongVersionCode();
            return pi.versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ 결과 표시

    private void show(Result r) {
        if (r.failed) {
            a.toast(r.message);
            return;
        }
        if (!r.newer) {
            a.toast(Pure.latestMessage(r.localVersion));
            return;
        }
        showNewerCard(r);
    }

    /** 새 버전 카드 — 새 버전·변경사항(notes)·[닫기] [다운로드] */
    private void showNewerCard(final Result r) {
        close();
        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, Pure.NEWER_TITLE, 17));
        TextView sub = SheetUi.askText(a, Pure.newerSummary(r.latestVersion, r.localVersion));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = a.dp(8);
        card.addView(sub, slp);

        final ScrollView notesScroll;
        if (r.notes != null && !r.notes.isEmpty()) {
            TextView notes = SheetUi.askText(a, r.notes);
            notes.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            notes.setTextColor(a.color(R.color.on_surface_variant));
            LinearLayout body = SheetUi.body(a);
            body.addView(notes, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            notesScroll = SheetUi.scroll(a, body);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = a.dp(10);
            card.addView(notesScroll, nlp);
        } else {
            notesScroll = null;
        }

        final Dialog[] holder = new Dialog[1];
        LinearLayout row = SheetUi.buttons(a, "닫기", v -> {
            if (holder[0] != null) holder[0].dismiss();
        }, "다운로드", a.accent(), a.onAccent(), v -> {
            if (holder[0] != null) holder[0].dismiss();
            download(r);
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = a.dp(16);
        card.addView(row, rlp);

        Dialog d = SheetUi.cardDialog(a, card);
        holder[0] = d;
        dialog = d;
        if (notesScroll != null) d.setOnShowListener(x -> SheetUi.capCard(a, card, notesScroll));
        d.setOnDismissListener(x -> {
            if (dialog == d) dialog = null;
        });
        d.show();
    }

    /**
     * [다운로드] — 시스템 DownloadManager로 공용 Downloads 폴더에 APK를 받는다(알림을 누르면 설치 화면).
     * 이미 파일이 있으면 DownloadManager가 이름을 바꿔 받는다. DownloadManager를 못 쓰면 브라우저로 연다.
     */
    void download(Result r) {
        String url = r.apkUrl != null && !r.apkUrl.isEmpty() ? r.apkUrl : r.releaseUrl;
        if (url == null || url.isEmpty()) {
            a.toast("내려받을 주소가 없어요");
            return;
        }
        String name = Pure.fileNameFor(r.apkUrl, r.latestVersion);
        try {
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setMimeType(APK_MIME);
            req.setTitle(name);
            req.setDescription("MyBrowser Anti AdBlock " + r.latestVersion + " 업데이트");
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            DownloadManager dm = (DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) throw new IllegalStateException("DownloadManager 없음");
            dm.enqueue(req);
            a.toast(name + " 다운로드를 시작했어요. 끝나면 알림을 눌러 설치하세요");
        } catch (Exception e) {
            openUrl(url);   // 폴백: 브라우저로 apk_url 열기
        }
    }

    /** 브라우저(또는 받은 앱)로 주소 열기 — 열 앱이 없어도 앱이 죽지 않는다 */
    void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
            a.toast("브라우저에서 업데이트 파일을 내려받아요");
        } catch (Exception e) {
            a.toast("브라우저를 열 수 없어요 — " + url);
        }
    }

    // ------------------------------------------------------------------ 결과·순수 계산

    /** 조회 결과 — 새 버전(newer) · 최신(latest) · 실패(error) */
    static final class Result {
        final boolean failed, newer;
        final String latestVersion, localVersion, notes, apkUrl, releaseUrl, message;

        private Result(boolean failed, boolean newer, String latestVersion, String localVersion,
                       String notes, String apkUrl, String releaseUrl, String message) {
            this.failed = failed;
            this.newer = newer;
            this.latestVersion = latestVersion;
            this.localVersion = localVersion;
            this.notes = notes;
            this.apkUrl = apkUrl;
            this.releaseUrl = releaseUrl;
            this.message = message;
        }

        static Result error(String message) {
            return new Result(true, false, "", "", "", "", "", message);
        }

        static Result latest(String latest, String local) {
            return new Result(false, false, latest, local, "", "", "", "");
        }

        static Result newer(String latest, String local, String notes, String apk, String release) {
            return new Result(false, true, latest, local, notes, apk, release, "");
        }
    }

    /** 안드로이드·org.json 없이 도는 순수 계산 — tests/UpdateCheckerCheck.java 가 확인한다 */
    static final class Pure {
        static final String UPDATE_LABEL = "업데이트 확인";
        static final String NEWER_TITLE = "새 버전이 있어요";

        private Pure() {
        }

        /**
         * versions.json의 앱 항목이 지금 설치본보다 새 것인가.
         * version_code(둘 다 있을 때) 우선 — 다르면 숫자 비교, 같으면 버전 문자열 숫자 비교. 없으면 문자열만.
         */
        static boolean isNewer(int remoteCode, int localCode, String remoteVer, String localVer) {
            if (remoteCode > 0 && localCode > 0 && remoteCode != localCode) return remoteCode > localCode;
            return compareVersion(remoteVer, localVer) > 0;
        }

        /** "2.0.86-ag" 처럼 숫자 뭉치를 차례로 견준다 — 왼쪽이 새로우면 +, 같으면 0, 옛것이면 - */
        static int compareVersion(String x, String y) {
            int[] a = versionParts(x), b = versionParts(y);
            int n = Math.max(a.length, b.length);
            for (int i = 0; i < n; i++) {
                int p = i < a.length ? a[i] : 0;
                int q = i < b.length ? b[i] : 0;
                if (p != q) return p > q ? 1 : -1;
            }
            return 0;
        }

        /** "v2.0.85-ag" → [2, 0, 85] — 숫자 뭉치만 차례로 (앞의 v·꼬리표 -ag 는 버린다) */
        static int[] versionParts(String v) {
            if (v == null) return new int[0];
            String[] parts = v.trim().split("\\D+");
            int n = 0;
            for (String p : parts) if (!p.isEmpty()) n++;
            int[] out = new int[n];
            int k = 0;
            for (String p : parts) {
                if (p.isEmpty()) continue;
                try {
                    out[k++] = Integer.parseInt(p);
                } catch (NumberFormatException e) {
                    out[k++] = Integer.MAX_VALUE;   // 너무 긴 숫자는 가장 큰 값으로
                }
            }
            return out;
        }

        /** 최신일 때 토스트 문구 */
        static String latestMessage(String localVer) {
            return "최신 버전입니다 (" + localVer + ")";
        }

        /** 새 버전 카드 첫 줄 */
        static String newerSummary(String latestVer, String localVer) {
            return "새 버전 " + latestVer + " 이 나왔어요\n지금 설치된 버전: " + localVer;
        }

        /** 확인하지 못한 까닭을 사용자가 읽을 말로 */
        static String reason(Throwable e) {
            if (e == null) return "알 수 없는 이유";
            if (e instanceof UnknownHostException) return "인터넷에 연결되어 있지 않은 것 같아요";
            if (e instanceof SocketTimeoutException) return "서버 응답이 늦어요 (시간 초과)";
            if ("JSONException".equals(e.getClass().getSimpleName())) return "업데이트 목록 형식이 달라요";
            if (e instanceof IOException) {
                String m = e.getMessage();
                if (m != null && m.startsWith("HTTP ")) return "업데이트 목록을 받지 못했어요 (" + m + ")";
                return "인터넷 연결을 확인해 주세요";
            }
            String m = e.getMessage();
            if (m == null || m.trim().isEmpty()) return "알 수 없는 이유";
            m = m.trim();
            return m.length() > 60 ? m.substring(0, 60) : m;
        }

        /** apk_url 주소 끝의 파일 이름 — 없거나 .apk가 아니면 "MyBrowser-Anti-<버전>.apk" */
        static String fileNameFor(String apkUrl, String version) {
            String name = "";
            if (apkUrl != null) {
                String path = apkUrl;
                int q = path.indexOf('?');
                if (q >= 0) path = path.substring(0, q);
                int slash = path.lastIndexOf('/');
                name = slash >= 0 ? path.substring(slash + 1) : path;
            }
            if (!name.isEmpty() && name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk")
                    && name.indexOf("..") < 0 && name.indexOf('\\') < 0) {
                return name;
            }
            String v = version == null || version.trim().isEmpty() ? "new" : version.trim();
            return "MyBrowser-Anti-AdBlock-" + v + ".apk";
        }
    }
}
