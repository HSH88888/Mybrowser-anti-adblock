package com.hsh.mybrowser;

import android.view.ViewGroup;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebView;

/**
 * 웹 화면 엔진(렌더러)이 죽었을 때 앱 전체가 꺼지지 않게 (2.0.44).
 *
 * <p>웹뷰는 페이지를 그리는 엔진을 따로 돌린다. 영상이 많은 페이지에서 메모리가 모자라 안드로이드가 엔진을
 * 끄거나 엔진이 스스로 죽으면 `WebViewClient.onRenderProcessGone`이 온다. 이것을 받지 않으면(기본 false)
 * **앱 전체가 강제 종료**된다. 여기서는 true를 돌려 앱을 살리고, 죽은 웹뷰는 다시 쓸 수 없으므로
 * 테마를 바꿀 때와 같은 길(`RELOAD_URL` + `recreate()`)로 화면을 새로 만들어 보던 페이지를 다시 연다.
 *
 * <p>본 화면(`a.web`)과 번역 창(`Translate.aiWeb`)은 같은 엔진을 써서 알림이 두 번 올 수 있다 —
 * `a.renderGone`으로 한 번만 처리한다. 같은 페이지가 연달아 엔진을 죽이면(20초 안에 또) 그 페이지 대신
 * 홈을 연다 — 다시 열기 → 또 죽음이 끝없이 반복되지 않게.
 *
 * <p>기능(Feature)이 아니다 — 웹뷰 클라이언트 두 곳(BrowserWebView.Client · Translate)이 부르는 도우미라
 * MainActivity 필드·features 목록에 넣지 않는다. 판단은 {@link Pure} (`tests/RenderRecoveryCheck.java`).
 */
final class RenderRecovery {
    private RenderRecovery() {
    }

    /** `WebViewClient.onRenderProcessGone`에서 그대로 돌려줄 값 (늘 true = 앱이 처리함, 앱을 끄지 않음) */
    static boolean onGone(MainActivity a, WebView view, RenderProcessGoneDetail detail) {
        // 죽은 웹뷰는 다시 쓸 수 없다 → 화면에서 떼어 낸다 (destroy는 onDestroy들이 한다)
        try {
            ViewGroup p = view == null ? null : (ViewGroup) view.getParent();
            if (p != null) p.removeView(view);
        } catch (RuntimeException ignored) {
        }
        if (a.renderGone) return true;   // 두 번째 알림(같은 엔진을 쓰는 다른 웹뷰) — 이미 다시 만드는 중
        a.renderGone = true;

        long now = System.currentTimeMillis();
        long last = a.prefs.getLong(Prefs.RENDER_GONE_AT, 0);
        boolean again = Pure.repeated(last, now);
        String target = Pure.target(a.currentUrl, again);
        // commit: 바로 다음 recreate()의 onCreate가 읽어야 한다
        a.prefs.edit()
                .putLong(Prefs.RENDER_GONE_AT, now)
                .putString(Prefs.RELOAD_URL, target)
                .commit();
        boolean crashed = detail != null && detail.didCrash();
        a.toast(Pure.message(again, crashed));
        // onSaveInstanceState가 죽은 웹뷰의 상태를 저장하지 않으므로(renderGone) onCreate는 RELOAD_URL로 연다
        a.ui.post(a::recreate);
        return true;
    }

    /** 안드로이드 없이 확인하는 부분 (tests/RenderRecoveryCheck.java) */
    static final class Pure {
        /** 지난번 엔진이 죽은 뒤 이 시간 안에 또 죽으면 같은 페이지를 다시 열지 않고 홈으로 */
        static final long REPEAT_MS = 20_000;

        static boolean repeated(long last, long now) {
            return last > 0 && now >= last && now - last <= REPEAT_MS;
        }

        /** 다시 열 주소: 보던 http(s) 페이지, 아니면(홈·빈 주소·file:·data: 또는 연달아 죽음) 홈 */
        static String target(String url, boolean repeated) {
            if (repeated || url == null) return HomeUrl.HOME;
            String u = url.trim();
            String low = u.toLowerCase(java.util.Locale.ROOT);
            if (!(low.startsWith("http://") || low.startsWith("https://"))) return HomeUrl.HOME;
            return u;
        }

        /** 사용자에게 보일 한 줄 (repeated = 연달아 죽어서 홈으로 감) */
        static String message(boolean repeated, boolean crashed) {
            String why = crashed ? "웹 화면이 멈췄어요" : "메모리가 부족해 웹 화면이 닫혔어요";
            return repeated ? why + " · 같은 페이지가 계속 멈춰서 홈을 열게요"
                    : why + " · 페이지를 다시 열게요";
        }
    }
}
