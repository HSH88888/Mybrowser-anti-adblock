/* 자동 스크롤 (AutoScroll.java): window.__mybAutoScroll(on, pxPerSec)
 * - 켜면 고른 속도(CSS px/초)로 천천히 내려감. requestAnimationFrame + 소수점 누적(느린 속도도 움직이게).
 * - 스크롤 대상: 보통 문서 전체. 문서가 안 움직이는 사이트(안쪽 div가 스크롤)는 화면에서 가장 큰 스크롤 칸.
 * - 끝 판단: 위치가 2초 동안 안 늘면 끝 → 맨 위로 부드럽게 → 위에 닿고 1초 뒤 다시 내려감.
 *   (인스타그램처럼 끝에서 새 글을 불러와 페이지가 늘면 그냥 계속 내려감)
 * - 화면을 만지면(touchstart·wheel) 멈추고, 손을 떼고 2초 뒤 이어서 (사용자 손과 싸우지 않게).
 * - 인스타그램 게시물 넘겨보기(ig_next.js) 중에는 쉼: window.__mybIgHold()가 참이면 스크롤 대신
 *   ig_next.js가 다음 게시물로 넘김 (끝나면 그 자리에서 다시 시작).
 * - 두 번 넣어도 하나만 돎 (이미 있으면 설정만 바꿈). 끄면 rAF 완전히 멈춤.
 * - 확인용: window.__mybAutoScrollInfo() → {on, speed, state, running, target}
 */
(function () {
    if (window.__mybAutoScroll) return;
    var END_MS = 2000, TOP_WAIT_MS = 1000, TOUCH_RESUME_MS = 2000, UP_MAX_MS = 6000;
    var S = {
        on: false, speed: 90, raf: 0, last: 0, acc: 0,
        target: null, pickedAt: 0,
        state: 'down',          // down: 내려가는 중, up: 맨 위로 가는 중, wait: 위에서 잠깐 쉼
        lastPos: 0, stillSince: 0, stateSince: 0,
        touching: false, pauseUntil: 0, paused: false, held: false
    };

    function now() { return performance.now(); }
    function docEl() { return document.scrollingElement || document.documentElement; }
    function isDoc(t) { return !t || t === docEl() || t === document.body || t === document.documentElement; }

    function docRange() {
        var d = docEl();
        return Math.max(d.scrollHeight, document.body ? document.body.scrollHeight : 0) - window.innerHeight;
    }

    /** 화면에서 가장 큰, 실제로 스크롤되는 칸 */
    function biggestScroller() {
        var best = null, bestArea = 0;
        var all = document.body ? document.body.getElementsByTagName('*') : [];
        var n = Math.min(all.length, 8000);
        for (var i = 0; i < n; i++) {
            var el = all[i];
            if (el.scrollHeight - el.clientHeight < 20 || el.clientHeight < 100) continue;
            var oy = getComputedStyle(el).overflowY;
            if (oy !== 'auto' && oy !== 'scroll' && oy !== 'overlay') continue;
            var r = el.getBoundingClientRect();
            var w = Math.min(r.right, window.innerWidth) - Math.max(r.left, 0);
            var h = Math.min(r.bottom, window.innerHeight) - Math.max(r.top, 0);
            var area = w > 0 && h > 0 ? w * h : 0;
            if (area > bestArea) { bestArea = area; best = el; }
        }
        return best;
    }

    function pickTarget() {
        S.pickedAt = now();
        if (docRange() > 10) { S.target = docEl(); return; }
        S.target = biggestScroller() || docEl();
    }

    function targetOk() {
        var t = S.target;
        if (!t) return false;
        if (isDoc(t)) return docRange() > 10;
        return t.isConnected && t.scrollHeight - t.clientHeight > 1;
    }

    function getPos() {
        return isDoc(S.target) ? (window.scrollY || docEl().scrollTop || 0) : S.target.scrollTop;
    }

    function setPos(y, smooth) {
        var o = { top: y, left: isDoc(S.target) ? window.scrollX : S.target.scrollLeft, behavior: smooth ? 'smooth' : 'instant' };
        try {
            if (isDoc(S.target)) window.scrollTo(o); else S.target.scrollTo(o);
        } catch (e) {
            if (isDoc(S.target)) window.scrollTo(0, y); else S.target.scrollTop = y;
        }
    }

    function resetStill(t) {
        S.lastPos = getPos();
        S.stillSince = t;
        S.acc = 0;
    }

    function setState(st, t) {
        S.state = st;
        S.stateSince = t;
        if (st === 'down') resetStill(t);
    }

    function tick(ts) {
        S.raf = 0;
        if (!S.on) return;
        var t = now();
        var dt = Math.min(Math.max(t - S.last, 0), 100); // 화면이 잠깐 멈췄다 와도 크게 튀지 않게
        S.last = t;

        // 화면을 만지는 중이거나 손을 뗀 지 2초가 안 됐으면 쉼
        if (S.touching || t < S.pauseUntil) {
            S.paused = true;
            S.raf = requestAnimationFrame(tick);
            return;
        }
        // 인스타그램 게시물 넘겨보기 중: 스크롤 대신 ig_next.js가 다음 게시물로 넘김
        var hold = false;
        try { hold = !!(window.__mybIgHold && window.__mybIgHold()); } catch (e) {}
        if (hold) {
            S.held = true;
            S.raf = requestAnimationFrame(tick);
            return;
        }
        if (S.held) {
            S.held = false;
            pickTarget();
            setState('down', t);
        }
        if (S.paused) {
            S.paused = false;
            pickTarget();
            setState('down', t); // 사용자가 움직인 자리에서 다시 시작, 끝 판단 타이머도 처음부터
        }
        // 스크롤 칸이 사라졌거나(페이지가 바뀜) 1초마다 못 움직이면 다시 고름
        if (!targetOk() || (S.state === 'down' && t - S.pickedAt > 1000 && t - S.stillSince > 500)) {
            var old = S.target;
            pickTarget();
            if (S.target !== old) resetStill(t);
        }

        var pos = getPos();
        if (S.state === 'down') {
            S.acc += S.speed * dt / 1000;
            if (S.acc >= 1) {
                var step = Math.floor(S.acc);
                S.acc -= step;
                setPos(pos + step, false);
            }
            var p2 = getPos();
            if (Math.abs(p2 - S.lastPos) > 0.5) {
                S.lastPos = p2;
                S.stillSince = t;
            } else if (t - S.stillSince >= END_MS) {
                setState('up', t);
                setPos(0, true);
            }
        } else if (S.state === 'up') {
            if (pos <= 1) {
                setState('wait', t);
            } else if (t - S.stateSince > UP_MAX_MS) {
                setPos(0, false); // 부드럽게 올라가다 끊기면 바로 맨 위로
                setState('wait', t);
            }
        } else if (S.state === 'wait') {
            if (t - S.stateSince >= TOP_WAIT_MS) setState('down', t);
        }
        S.raf = requestAnimationFrame(tick);
    }

    function pauseTouch() { S.touching = true; }
    function releaseTouch() {
        S.touching = false;
        S.pauseUntil = now() + TOUCH_RESUME_MS;
    }
    var opt = { capture: true, passive: true };
    window.addEventListener('touchstart', pauseTouch, opt);
    window.addEventListener('touchend', releaseTouch, opt);
    window.addEventListener('touchcancel', releaseTouch, opt);
    window.addEventListener('wheel', function () { S.pauseUntil = now() + TOUCH_RESUME_MS; }, opt);

    // 켜짐·꺼짐이 바뀌면 알림 (ig_next.js가 이 신호로 자동 넘김 감시를 시작·멈춤)
    function signal() {
        try { window.dispatchEvent(new CustomEvent('myb-autoscroll', { detail: { on: S.on } })); } catch (e) {}
    }
    window.__mybAutoScroll = function (on, pxPerSec) {
        if (pxPerSec > 0) S.speed = pxPerSec;
        if (!on) {
            var was = S.on;
            S.on = false;
            if (S.raf) cancelAnimationFrame(S.raf);
            S.raf = 0;
            if (was) signal();
            return;
        }
        if (S.on && S.raf) return; // 이미 도는 중: 속도만 바꿈
        S.on = true;
        S.last = now();
        S.touching = false;
        S.paused = false;
        pickTarget();
        setState('down', S.last);
        S.raf = requestAnimationFrame(tick);
        signal();
    };

    window.__mybAutoScrollInfo = function () {
        var t = S.target;
        return {
            on: S.on, speed: S.speed, state: S.state, running: !!S.raf,
            target: !t || isDoc(t) ? 'document' : (t.id || t.tagName)
        };
    };
})();
