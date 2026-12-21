/* 인스타그램 화면 모양 고정 (IgLayout.java): window.__mybIgFit(widthDp, on, breakPx, fitPx)
 * 웹 인스타그램은 폭이 약 736px 이상이면 넓은 화면 모양(왼쪽 메뉴·게시물 팝업 등, 글자·사진 크기도 다름)으로 바뀜.
 * 폴드를 펼친 화면은 폭이 이 경계 근처(세로 약 750, 가로 약 830 — 기기 설정·작업 표시줄에 따라 다름)라
 * 펼칠 때·돌릴 때마다 모양이 왔다 갔다 함 → 폭이 경계 이상이면 페이지가 보는 폭을 fitPx(720)로 고정하고
 * 그만큼 확대해서 화면을 채움 (= 접은 화면과 같은 휴대폰 모양, 조금 크게). 경계 밑(앞화면)은 그대로 device-width.
 * - viewport meta의 width·initial-scale·minimum-scale만 고침 (손가락 확대 force_zoom.js는 maximum-scale·user-scalable만 고침
 *   → 서로 안 겹침). minimum-scale = initial-scale로 둬서 넓은 요소가 생겨도 화면이 저절로 작아지지(축소 맞춤) 않게.
 * - 인스타그램이 viewport를 다시 쓰면(화면이 바뀔 때) 감시해서 다시 맞춤. 꺼짐(on=false)이면 원래대로(device-width).
 * - 2.0.51 — 11/24 이전 방식으로 되돌림(사용자 지시): viewport가 바뀌면 **즉시** 다시 고친다(잠금 없음).
 *   잠금(0.5초에 6번)이 있으면 인스타그램이 연달아 다시 쓸 때 잠깐 넓은 화면(PC 모양)이 되어 게시물이 팝업으로 뜨고 찌그러졌다.
 *   잠금의 원인이던 '손가락으로 축소'는 50c10ec에서 이미 지웠다 — 잠금을 다시 넣지 말 것 (docs/sites/instagram.md).
 * - 확인용: window.__mybIgFitInfo()
 */
(function () {
    if (window.__mybIgFit) return;
    var W = 0, ON = true, BREAK = 736, FIT = 720, obs = null;

    function num(x) { return Math.round(x * 10000) / 10000; }
    function want() {
        if (ON && W >= BREAK) return { width: String(FIT), scale: num(W / FIT) };
        return { width: 'device-width', scale: 1 };
    }
    function parse(c) {
        var o = {}, order = [];
        (c || '').split(/[,;]/).forEach(function (p) {
            var kv = p.split('=');
            var k = (kv[0] || '').trim().toLowerCase();
            if (!k) return;
            if (!(k in o)) order.push(k);
            o[k] = (kv[1] || '').trim();
        });
        return { o: o, order: order };
    }
    function fixOne(m) {
        var w = want(), p = parse(m.getAttribute('content'));
        var o = p.o, s = String(w.scale);
        var max = parseFloat(o['maximum-scale']);
        if (o.width === w.width && o['initial-scale'] === s && o['minimum-scale'] === s && !(max < w.scale)) return;
        o.width = w.width;
        o['initial-scale'] = s;
        o['minimum-scale'] = s;
        if (max < w.scale) o['maximum-scale'] = s;
        ['width', 'initial-scale', 'minimum-scale', 'maximum-scale'].forEach(function (k) {
            if (k in o && p.order.indexOf(k) < 0) p.order.push(k);
        });
        m.setAttribute('content', p.order.filter(function (k) { return k in o; }).map(function (k) {
            return o[k] === '' ? k : k + '=' + o[k];
        }).join(', '));
    }
    function fixReelCss() {
        var id = '__mybIgReelFit';
        var el = document.getElementById(id);
        var need = ON && W >= BREAK && /^\/reels?(\/|$)/.test(location.pathname || '');
        if (!need) {
            if (el) el.remove();
            return;
        }
        if (el) return;
        var st = document.createElement('style');
        st.id = id;
        // 폴드 펼친 세로·가로 화면에서 9:16 릴스 위아래 잘림·태스크바 충돌 방지 (원본 비율 유지, 확대는 전용 버튼으로)
        st.textContent = 'video{object-fit:contain!important;max-height:100dvh!important;max-width:100%!important;}';
        (document.head || document.documentElement).appendChild(st);
    }
    function fix() {
        if (!W) return;
        var ms = document.querySelectorAll('meta[name="viewport"]');
        if (!ms.length && document.head) {
            var m = document.createElement('meta');
            m.name = 'viewport';
            m.content = 'width=device-width, initial-scale=1';
            document.head.appendChild(m);
            ms = [m];
        }
        for (var i = 0; i < ms.length; i++) fixOne(ms[i]);
        fixReelCss();
    }

    // 11/25 6bc8a2e — 검색 팝업([role=dialog]) 뒤 배경 스크롤 막기 (2.0.51 되돌림 때도 남김)
    function initModalScrollLock() {
        if (window.__mybIgModalLock) return;
        window.__mybIgModalLock = 1;
        if (!document.getElementById('__mybIgModalCss')) {
            var st = document.createElement('style');
            st.id = '__mybIgModalCss';
            st.textContent = '[role="dialog"],[role="dialog"] *{overscroll-behavior:contain!important;}';
            (document.head || document.documentElement).appendChild(st);
        }
        var mTouch = null;
        function findScrollable(el, root) {
            for (var cur = el; cur && cur !== root && cur !== document.body; cur = cur.parentElement) {
                var cs = null;
                try { cs = getComputedStyle(cur); } catch (e) {}
                if (cs && (cs.overflowY === 'auto' || cs.overflowY === 'scroll') && cur.scrollHeight > cur.clientHeight + 2) {
                    return cur;
                }
            }
            return null;
        }
        document.addEventListener('touchstart', function (e) {
            mTouch = null;
            if (!e.touches || e.touches.length !== 1) return;
            var t = e.target && e.target.closest ? e.target.closest('[role="dialog"]') : null;
            if (!t) return;
            var r = t.getBoundingClientRect ? t.getBoundingClientRect() : null;
            if (r && (r.width < 50 || r.height < 50)) return;
            mTouch = {
                x: e.touches[0].clientX,
                y: e.touches[0].clientY,
                sc: findScrollable(e.target, t)
            };
        }, { capture: true, passive: true });
        document.addEventListener('touchmove', function (e) {
            if (!mTouch || !e.touches || e.touches.length !== 1) { mTouch = null; return; }
            var dx = e.touches[0].clientX - mTouch.x;
            var dy = e.touches[0].clientY - mTouch.y;
            if (Math.abs(dx) > Math.abs(dy) * 1.15) return; // 가로 캐러셀 넘기기는 그대로 통과
            var sc = mTouch.sc;
            if (!sc) {
                if (e.cancelable) e.preventDefault(); // 사진·영상·여백 위 세로 스크롤이 뒤 배경으로 새는 것 차단
                return;
            }
            var atTop = sc.scrollTop <= 0 && dy > 0;
            var atBot = sc.scrollTop + sc.clientHeight >= sc.scrollHeight - 1 && dy < 0;
            if ((atTop || atBot) && e.cancelable) e.preventDefault();
        }, { capture: true, passive: false });
        document.addEventListener('touchend', function () { mTouch = null; }, { capture: true, passive: true });
        document.addEventListener('touchcancel', function () { mTouch = null; }, { capture: true, passive: true });
    }

    window.__mybIgFit = function (widthDp, on, breakPx, fitPx) {
        W = +widthDp || 0;
        ON = on !== false;
        if (breakPx > 0) BREAK = breakPx;
        if (fitPx > 0) FIT = fitPx;
        fix();
        initModalScrollLock();
        if (!obs) {
            obs = new MutationObserver(fix);
            obs.observe(document.documentElement, { subtree: true, childList: true, attributes: true, attributeFilter: ['content'] });
        }
        return want();
    };
    window.__mybIgFitInfo = function () {
        var m = document.querySelector('meta[name="viewport"]');
        return { w: W, on: ON, want: want(), meta: m ? m.content : null, innerWidth: innerWidth };
    };
})();
