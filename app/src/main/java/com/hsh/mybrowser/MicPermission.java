package com.hsh.mybrowser;

import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.webkit.PermissionRequest;

import java.util.Locale;

/**
 * 웹페이지 마이크 사용 (구글 AI 모드·검색의 음성 입력 등).
 * 웹뷰는 페이지가 마이크를 달라고 해도 기본으로 거절함 → 그래서 "브라우저에서 마이크 액세스를 사용 설정하세요"가 떴음.
 * 1) 앱 자체의 마이크 권한(RECORD_AUDIO)이 없으면 안드로이드에 한 번 물어봄
 * 2) 구글·네이버(음성 검색)는 바로 허용, 다른 사이트는 처음 한 번 물어보고 '허용'한 사이트는 기억 (Prefs.MIC_SITES)
 * 마이크 말고 다른 것(카메라 등)은 지금처럼 거절.
 *
 * <p><b>1.0.129 (코드 감사):</b>
 * ① 사이트를 `Prefs.MIC_SITES`에 기억하는 때를 **앱 마이크 권한까지 실제로 허용된 뒤**로 미뤘다.
 *    예전에는 안내 창의 [허용]을 누르는 순간 `remember(site)`를 불러, 이어서 뜬 안드로이드 권한 창에서
 *    **거절해도** 그 사이트가 기억됐다 — 다음부터는 묻지 않고 바로 시도했고, 앱 권한이 없어 매번 실패했다.
 * ② 자동 허용(`trusted`)과 기억한 사이트는 **https** 일 때만 — http로 내려간 같은 사이트에 마이크를
 *    묻지도 않고 열어 주지 않는다 (`www.`/`m.`/`mobile.` 정규화는 그대로: 같은 사이트로 보이게).
 * ③ 페이지가 요청을 취소하면(`onPermissionRequestCanceled`) 기다리던 권한 창·안내 창을 그 요청 것만 정리한다.
 */
final class MicPermission implements Feature {
    static final int REQ_RECORD_AUDIO = 31;
    static final String MIC = PermissionRequest.RESOURCE_AUDIO_CAPTURE;

    final MainActivity a;
    /** 안드로이드 권한 창이 떠 있는 동안 기다리는 페이지 요청 */
    PermissionRequest pending;
    /** 그 요청의 사이트·스킴 — 권한이 실제로 허용된 뒤에만 기억한다 (1.0.129) */
    String pendingSite = "";
    String pendingScheme = "";
    /** 안내 창(허용/거절)을 띄운 페이지 요청 — 취소되면 이 창을 닫는다 (1.0.129) */
    PermissionRequest asking;
    AlertDialog askDialog;

    MicPermission(MainActivity a) {
        this.a = a;
    }

    @Override
    public void onDestroy() {
        dropAsk(true);
        if (pending != null) {
            safeDeny(pending);
            pending = null;
            pendingSite = "";
            pendingScheme = "";
        }
    }

    /** 웹뷰(본 화면·번역 창)의 WebChromeClient.onPermissionRequest 에서 부름 */
    void onRequest(PermissionRequest req) {
        a.runOnUiThread(() -> handle(req));
    }

    void handle(PermissionRequest req) {
        boolean wantsMic = false;
        for (String r : req.getResources()) if (MIC.equals(r)) wantsMic = true;
        if (!wantsMic) {
            safeDeny(req);
            return;
        }
        String site = siteOf(req.getOrigin());
        String scheme = schemeOf(req.getOrigin());
        if (trusted(scheme, site) || remembered(site, scheme)) {
            grantWithAppPermission(req, site, scheme);
            return;
        }
        dropAsk(true);   // 앞서 떠 있던 안내 창은 그 요청을 거절하고 정리 — 창이 겹치지 않게
        asking = req;
        AlertDialog d = new AlertDialog.Builder(a)
                .setTitle("마이크 사용")
                .setMessage(site + " 사이트가 마이크를 쓰려고 해요. (음성 입력)")
                .setPositiveButton("허용", (x, w) -> {
                    asking = null;
                    askDialog = null;
                    grantWithAppPermission(req, site, scheme);   // 앱 권한까지 허용된 뒤에만 기억한다 (1.0.129)
                })
                .setNegativeButton("거절", (x, w) -> {
                    asking = null;
                    askDialog = null;
                    safeDeny(req);
                })
                .setOnCancelListener(x -> {   // 바깥 누름·뒤로 가기
                    if (asking == req) {
                        asking = null;
                        askDialog = null;
                        safeDeny(req);
                    }
                })
                .create();
        askDialog = d;
        d.show();
    }

    /** 앱 권한이 있으면 바로 허용, 없으면 안드로이드 권한 창을 띄우고 답을 기다림 */
    void grantWithAppPermission(PermissionRequest req, String site, String scheme) {
        if (a.checkSelfPermission("android.permission.RECORD_AUDIO") == PackageManager.PERMISSION_GRANTED) {
            remember(site, scheme);   // 실제로 허용된 뒤에만 기억 (https만) — 1.0.129
            safeGrant(req);
            return;
        }
        if (pending != null && pending != req) safeDeny(pending);
        pending = req;
        pendingSite = site;
        pendingScheme = scheme;
        a.requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, REQ_RECORD_AUDIO);
    }

    /** MainActivity.onRequestPermissionsResult 에서 부름 */
    void onAppPermissionResult(int[] results) {
        PermissionRequest req = pending;
        String site = pendingSite;
        String scheme = pendingScheme;
        pending = null;
        pendingSite = "";
        pendingScheme = "";
        if (req == null) return;
        if (results != null && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            remember(site, scheme);   // 안드로이드 권한까지 허용된 지금에서야 기억한다 (1.0.129)
            safeGrant(req);
        } else {
            safeDeny(req);
            a.toast("마이크 권한이 없어 음성 입력을 쓸 수 없어요. 휴대폰 설정 > 애플리케이션 > 내 브라우저 > 권한에서 켤 수 있어요");
        }
    }

    /**
     * 페이지가 요청을 취소함 — `WebChromeClient.onPermissionRequestCanceled`(본 화면·번역 창)가 부른다 (1.0.129).
     * 페이지를 떠났으므로 **그 요청 것만** 조용히 버린다(거절을 다시 보내지 않는다 — 취소된 요청이라 답이 없다).
     */
    void onCanceled(PermissionRequest req) {
        if (req == null) return;
        if (pending == req) {
            pending = null;
            pendingSite = "";
            pendingScheme = "";
        }
        if (asking == req) {
            asking = null;
            AlertDialog d = askDialog;
            askDialog = null;
            if (d != null) {
                d.setOnDismissListener(null);
                if (d.isShowing()) d.dismiss();
            }
        }
    }

    /** 앞서 떠 있던 안내 창을 닫는다 (원하면 그 요청을 거절) */
    private void dropAsk(boolean deny) {
        PermissionRequest old = asking;
        asking = null;
        AlertDialog d = askDialog;
        askDialog = null;
        if (d != null) {
            d.setOnDismissListener(null);
            if (d.isShowing()) d.dismiss();
        }
        if (deny) safeDeny(old);
    }

    /** 페이지가 이미 떠났거나 취소된 요청에 답하다 앱이 죽지 않게 */
    static void safeDeny(PermissionRequest req) {
        if (req == null) return;
        try {
            req.deny();
        } catch (RuntimeException ignored) {
        }
    }

    static void safeGrant(PermissionRequest req) {
        if (req == null) return;
        try {
            req.grant(new String[]{MIC});
        } catch (RuntimeException ignored) {
        }
    }

    // ------------------------------------------------------------------ 사이트

    static String siteOf(Uri origin) {
        return origin == null ? "" : Pure.site(origin.getHost());
    }

    static String schemeOf(Uri origin) {
        return origin == null ? "" : Pure.scheme(origin.getScheme());
    }

    /** 음성 검색을 쓰는 구글·네이버는 묻지 않음 — **https** 이고, google 뒤가 com / co.kr / kr 같은 끝 주소일 때만 */
    static boolean trusted(String scheme, String site) {
        return Pure.trusted(scheme, site);
    }

    boolean remembered(String site, String scheme) {
        return Pure.remembered(a.prefs.getString(Prefs.MIC_SITES, ""), site, scheme);
    }

    /** 허용한 사이트를 기억한다 — 앱 권한까지 실제로 허용된 뒤에만, https만 (1.0.129) */
    void remember(String site, String scheme) {
        String cur = a.prefs.getString(Prefs.MIC_SITES, "");
        String next = Pure.remember(cur, site, scheme);
        if (!next.equals(cur)) a.prefs.edit().putString(Prefs.MIC_SITES, next).apply();
    }

    /** 안드로이드 없이 도는 부분 (tests/MicPermissionCheck.java) — 안드로이드 클래스를 넣지 말 것 */
    static final class Pure {
        private Pure() {
        }

        /** 호스트 정규화 — www.·m.·mobile.을 떼고 소문자로 (같은 사이트를 한 이름으로 보이게) */
        static String site(String host) {
            if (host == null) return "";
            String h = host.trim().toLowerCase(Locale.ROOT);
            for (String p : new String[]{"www.", "m.", "mobile."}) if (h.startsWith(p)) return h.substring(p.length());
            return h;
        }

        static String scheme(String scheme) {
            return scheme == null ? "" : scheme.trim().toLowerCase(Locale.ROOT);
        }

        /**
         *음성 검색을 쓰는 구글·네이버는 묻지 않는다 — 단 **https** 일 때만 (1.0.129).
         * google.com.가짜.com 같은 주소는 안 됨: google 뒤는 com / co.kr / kr 같은 끝 주소만.
         */
        static boolean trusted(String scheme, String host) {
            String site = site(host);
            if (!"https".equals(scheme) || site.isEmpty()) return false;
            return site.matches("([a-z0-9-]+\\.)*google\\.(com|[a-z]{2,3}(\\.[a-z]{2})?)")
                    || site.equals("naver.com") || site.endsWith(".naver.com");
        }

        /** 한 번 허용한 사이트 목록에 있는가 — https만 (http로 내려간 같은 사이트에 자동 허용하지 않는다) */
        static boolean remembered(String list, String host, String scheme) {
            String site = site(host);
            if (!"https".equals(scheme) || site.isEmpty()) return false;
            String all = list == null ? "" : list;
            return ("," + all + ",").contains("," + site + ",");
        }

        /**
         * 허용한 사이트 목록에 더한 새 목록 — https만, 이미 있으면 그대로, 빈 목록이면 사이트 하나.
         * 저장하는 때(앱 권한까지 허용된 뒤)는 부르는 쪽이 정한다 (1.0.129).
         */
        static String remember(String list, String host, String scheme) {
            String all = list == null ? "" : list;
            String site = site(host);
            if (!"https".equals(scheme) || site.isEmpty()) return all;
            if (all.isEmpty()) return site;
            if (remembered(all, site, scheme)) return all;
            return all + "," + site;
        }
    }
}
