package com.hsh.mybrowser;

import android.app.Dialog;
import android.content.pm.PackageManager;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.webkit.GeolocationPermissions;

/**
 * 웹 지도(네이버 지도·구글 지도 등)의 '현재 위치' — GPS 위치 권한 (1.0.94).
 *
 * <p>웹뷰는 페이지가 위치를 달라고 해도 기본으로 아무 답도 하지 않음(거절) → 지도에서 현재 위치가 동작하지 않았다.
 * <ol>
 *   <li>페이지가 위치를 요청하면 둥근 카드로 한 번 묻는다 — 어느 사이트인지, 사이트에 전달되는 것과
 *       앱이 따로 수집·저장하지 않는다는 안내까지</li>
 *   <li>[허용]이면 안드로이드 런타임 위치 권한을 확인하고, 없으면 한 번 물어본 뒤 결과대로 페이지에 답한다
 *       (정확한 위치 또는 대략 위치 중 하나만 허용해도 지도는 쓸 수 있어 true)</li>
 *   <li>[거부]·창 닫기·앱 끝(onDestroy)·새 요청이 오면 기다리던 콜백을 false로 정리 (누수·중복 호출 방지)</li>
 * </ol>
 *
 * <p><b>1.0.129 (코드 감사 — 늦게 도착한 답이 다른 요청에 전달되던 것):</b> 요청마다 번호(`token`)를 매기고,
 * 안드로이드 권한 창을 띄운 요청의 번호(`permToken`)를 따로 둔다. `onPermissionResult`·카드의 닫힘은
 * **지금 유효한 같은 번호의 요청에만** 답한다 — 그사이 새 요청이 왔거나 정리됐으면(`reset`) 옛 결과는 버린다.
 * 예전에는 위치 권한 창이 떠 있는 동안 새 요청이 오면, 늦게 도착한 옛 결과가 **새 요청**에 허용/거절로 전달됐고,
 * 옛 카드의 닫힘도 새 요청을 거절할 수 있었다. 안내 문구도 "사이트에 전달"과 "앱은 수집·저장하지 않음"을
 * 나눠 적는다.
 *
 * <p>위치 값 자체는 앱이 받아 보지도 저장하지도 않는다 — 웹뷰가 페이지에 직접 건넨다.
 * 페이지 쪽 일은 웹뷰가 하므로 넣을 스크립트(pageScript)는 없다.
 */
final class GeoPermission implements Feature {

    /** 안드로이드 위치 권한 창을 띄울 때의 요청 번호 (MicPermission.REQ_RECORD_AUDIO와 겹치지 않게) */
    static final int REQ_LOCATION = 32;
    static final String FINE = "android.permission.ACCESS_FINE_LOCATION";
    static final String COARSE = "android.permission.ACCESS_COARSE_LOCATION";

    /** 안내 카드 최대 폭 (폴드 커버 화면에서도 안 잘리게 SheetUi.cardDialog 규칙을 그대로 씀) */
    static final float CARD_MAX_DP = 360f;

    final MainActivity a;

    /** 안내 카드·안드로이드 권한 창이 떠 있는 동안 기다리는 페이지 요청 (없으면 null) */
    GeolocationPermissions.Callback pending;
    String pendingOrigin = "";
    /** 지금 유효한 요청 번호 — 요청마다 하나씩 늘어난다 (0 = 기다리는 요청 없음). 1.0.129 */
    int token = 0;
    /** 안드로이드 권한 창을 띄운 요청의 번호 (0 = 없음) — 늦게 온 결과가 새 요청에 답하지 않게 */
    int permToken = 0;
    /** 지금 떠 있는 안내 카드 (앱이 끝나거나 새 요청이 오면 닫는다) */
    Dialog card;
    /** [허용]을 눌러 닫혔는지 — 아니면(거부·바깥 누름·뒤로) 닫힐 때 거절로 답한다 */
    boolean allowing;

    GeoPermission(MainActivity a) {
        this.a = a;
    }

    /** BrowserWebView.Chrome.onGeolocationPermissionsShowPrompt 에서 부름 */
    void onPrompt(String origin, GeolocationPermissions.Callback callback) {
        a.runOnUiThread(() -> handle(origin, callback));
    }

    void handle(String origin, GeolocationPermissions.Callback callback) {
        if (callback == null) return;
        reset();                 // 이전에 기다리던 요청은 거절로 정리 (그 요청 번호도 버린다)
        final int t = ++token;
        pending = callback;
        pendingOrigin = origin == null ? "" : origin;
        allowing = false;

        LinearLayout box = SheetUi.card(a, 24);
        box.addView(SheetUi.heading(a, Pure.TITLE, 17));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = a.dp(10);
        box.addView(SheetUi.askText(a, Pure.bodyText(pendingOrigin)), blp);

        final Dialog[] holder = new Dialog[1];
        LinearLayout row = SheetUi.buttons(a, "거부", v -> {
            if (holder[0] != null) holder[0].dismiss();          // 닫히면 onDismiss가 거절로 답한다
        }, "허용", a.accent(), a.onAccent(), v -> {
            allowing = true;
            if (holder[0] != null) holder[0].dismiss();
            askAndroidPermission(t);
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = a.dp(18);
        box.addView(row, rlp);

        Dialog d = SheetUi.cardDialog(a, box, CARD_MAX_DP);
        holder[0] = d;
        card = d;
        d.setOnDismissListener(x -> {
            if (card == d) card = null;
            // 이 카드의 요청이 아직 유효할 때만 거절로 답한다 — 그사이 새 요청·정리(reset)가 있었으면
            // 그 요청은 새 요청이거나 이미 답한 것이라 건드리지 않는다 (1.0.129)
            if (!allowing && Pure.sameScope(t, token)) answer(false);
        });
        d.show();
    }

    /** [허용] 뒤: 앱에 위치 권한이 있으면 바로 허용, 없으면 안드로이드 권한 창을 띄우고 답을 기다린다 */
    void askAndroidPermission(int t) {
        if (!Pure.sameScope(t, token)) return;   // 그사이 새 요청·정리 — 옛 요청 대신 답하지 않는다
        if (a.checkSelfPermission(FINE) == PackageManager.PERMISSION_GRANTED
                || a.checkSelfPermission(COARSE) == PackageManager.PERMISSION_GRANTED) {
            answer(true);
            return;
        }
        // 정확한 위치·대략 위치를 함께 물어야 안드로이드 12+에서 '대략' 선택지가 나온다
        permToken = t;
        a.requestPermissions(new String[]{FINE, COARSE}, REQ_LOCATION);
    }

    /** MainActivity.onRequestPermissionsResult 에서 부름 */
    void onPermissionResult(int[] grantResults) {
        int t = permToken;
        permToken = 0;
        if (!Pure.sameScope(t, token)) return;   // 늦게 도착한 옛 요청의 결과 — 지금 요청에 답하지 않는다 (1.0.129)
        boolean granted = Pure.hasAnyLocationGrant(grantResults);
        answer(granted);
        if (!granted) {
            a.toast("위치 권한이 없어 현재 위치를 쓸 수 없어요. 휴대폰 설정 > 애플리케이션 > 내 브라우저 > 권한에서 켤 수 있어요");
        }
    }

    /**
     * 기다리던 요청에 답하고 비운다 (retain=false — 사이트별로 기억하지 않고 매번 묻는다).
     * 부르는 쪽이 이미 {@link Pure#sameScope}로 지금 요청인지 확인한 뒤에만 부른다 — 한 번 답하면 번호를 비워
     * 같은 요청에 두 번 답하지 않는다 (1.0.129).
     */
    void answer(boolean granted) {
        token = 0;
        permToken = 0;
        GeolocationPermissions.Callback cb = pending;
        String origin = pendingOrigin;
        pending = null;
        pendingOrigin = "";
        if (cb != null) cb.invoke(origin, granted, false);
    }

    /**
     * 기다리던 요청·떠 있는 카드를 정리하고 페이지에는 거절로 답한다 (새 요청이 오거나 앱이 끝날 때).
     * 요청 번호를 먼저 비워, 닫히는 카드의 `onDismiss`와 늦게 오는 권한 결과가 다시 답하지 않게 한다 (1.0.129).
     */
    void reset() {
        token = 0;
        permToken = 0;
        Dialog d = card;
        card = null;
        allowing = true;
        if (d != null && d.isShowing()) d.dismiss();
        answer(false);
        allowing = false;
    }

    @Override
    public void onDestroy() {
        reset();
    }

    /** 안드로이드 없이 도는 부분 (tests/GeoPermissionCheck.java) */
    static final class Pure {
        /** PackageManager.PERMISSION_GRANTED와 같은 값 (순수 자바라 안드로이드 상수를 못 씀) */
        static final int GRANTED = 0;
        static final String TITLE = "📍 위치 정보 사용";
        /**
         * 안내 문구 — **사이트에 전달되는 것**과 **앱이 따로 수집·저장하지 않는 것**을 나눠 적는다 (1.0.129).
         * 예전 문구("기기 안에서만 지도 표시 등에 사용되며 …")는 사이트가 위치를 받는다는 사실을 흐려서,
         * 사용자가 '앱만 쓰고 아무 데도 안 간다'고 오해할 수 있었다.
         */
        static final String TAIL =
                "허용하면 이 사이트에 현재 위치가 전달됩니다. 브라우저 앱은 위치 정보를 별도로 수집·저장하지 않습니다.";
        /** 호스트를 모를 때(about:blank·file:// 등) 사이트 대신 쓰는 말 */
        static final String NO_HOST = "이 사이트";

        private Pure() {
        }

        /**
         * 페이지가 알려 준 origin → 안내에 쓸 호스트. 모르면 "".
         * "https://map.naver.com:443/a?b#c" → "map.naver.com" · "null"·"file://" → ""
         */
        static String hostLabel(String origin) {
            if (origin == null) return "";
            String s = origin.trim();
            int scheme = s.indexOf("://");
            if (scheme >= 0) s = s.substring(scheme + 3);
            int at = s.lastIndexOf('@');
            if (at >= 0) s = s.substring(at + 1);
            int end = s.length();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '/' || c == '?' || c == '#') {
                    end = i;
                    break;
                }
            }
            s = s.substring(0, end);
            int colon = s.lastIndexOf(':');
            if (colon >= 0) s = s.substring(0, colon);
            if (!s.contains(".")) return "";   // "null"·"about"·"localhost" 같은 것은 사이트 이름으로 쓰지 않는다
            return s.toLowerCase(java.util.Locale.ROOT);
        }

        /** 안내 카드 본문 — 무엇을 하는지 + 사이트 전달과 앱 미수집을 나눈 안내 */
        static String bodyText(String origin) {
            String h = hostLabel(origin);
            return (h.isEmpty() ? NO_HOST : h) + "에서 현재 위치를 요청합니다.\n\n" + TAIL;
        }

        /** 권한 결과에 정확한 위치·대략 위치 중 하나라도 허용이 있는지 (대략만 허용해도 지도는 쓸 수 있다) */
        static boolean hasAnyLocationGrant(int[] grantResults) {
            if (grantResults == null) return false;
            for (int r : grantResults) if (r == GRANTED) return true;
            return false;
        }

        /**
         * 이 답(안드로이드 권한 결과·카드 닫힘)이 **지금 유효한 요청**의 것인가 (1.0.129).
         * 요청마다 번호를 매기고, 번호가 같을 때만 답한다 — 늦게 도착한 옛 요청의 답이 새 요청에 가지 않게.
         * 0은 "기다리는 요청 없음"이라 어느 쪽이든 false.
         */
        static boolean sameScope(int askToken, int currentToken) {
            return askToken != 0 && askToken == currentToken;
        }
    }
}
