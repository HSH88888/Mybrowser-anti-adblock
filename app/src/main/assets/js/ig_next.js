/* 인스타그램 프로필 넘겨보기 (사용자 요청: 유튜브 쇼츠처럼)
 * 인스타그램 웹은 프로필에서 게시물을 누르면 그 게시물 하나만 열리고 다음 게시물로 안 이어짐 → 앱이 이어 줌.
 * - 프로필(/아이디/, /아이디/reels/, /아이디/tagged/)에서 게시물을 누르는 순간 그 화면의 게시물 순서를 기억
 *   (sessionStorage 'mybIgNext' — 페이지를 새로 불러와도 남음).
 * - 기억한 목록 안의 게시물 화면에서 사진·영상 위를 위아래로 쓸면: 손가락을 위로 = 다음(아래) 게시물,
 *   아래로 = 이전(위) 게시물. 영상·사진 밖을 쓸면 평소처럼 스크롤(댓글 보기). 옆으로 쓸기는 인스타그램 것 그대로.
 * - 넘기는 방법: 뒤로 가기로 프로필에 돌아가 다음 칸을 눌러 줌 (인스타그램이 프로필을 기억하고 있어 빠름,
 *   끝에 가까우면 아래로 내려 더 불러옴). 그동안 프로필이 비치지 않게 화면을 덮음. 안 되면 주소로 바로 이동.
 * - ⇊ 자동 스크롤(auto_scroll.js)이 켜져 있으면 게시물 화면에서는 스크롤 대신 자동으로 다음 게시물:
 *   영상은 끝까지 보면(인스타그램은 반복 재생 → 처음으로 돌아가는 순간), 사진은 몇 초(속도에 따라 8·5·3초),
 *   여러 장 게시물은 사진 장이면 나머지 장은 건너뛰고 바로 다음 게시물(#72, 사용자 요청), 영상 장이면 끝난 뒤 다음 장.
 *   마지막 게시물(더 불러와도 없음) 다음은 첫 게시물로 → 반복.
 *   이때 auto_scroll.js는 window.__mybIgHold()가 참이면 쉼.
 * - 확인용: window.__mybIg() → {active, index, count, nav}, window.__mybIgPhotoMs(ms) = 사진 시간 바꾸기(테스트용)
 */
(function () {
    if (window.__mybIg) return;
    var KEY = 'mybIgNext';
    var POST_RE = /\/(?:p|reel|reels)\/([A-Za-z0-9_-]+)/;
    var RESERVED = { explore: 1, reels: 1, reel: 1, p: 1, direct: 1, accounts: 1, stories: 1, about: 1, legal: 1, challenge: 1 };
    var photoMsOverride = 0;

    function now() { return Date.now(); }
    function postId(path) { var m = POST_RE.exec(path || ''); return m ? m[1] : null; }
    function isProfile(path) {
        var m = /^\/([^\/]+)\/(?:(?:reels|tagged)\/)?$/.exec(path || '');
        return !!m && !RESERVED[m[1]];
    }

    // ---------------------------------------------------------------- 기억한 목록
    var ctx = null;
    try { ctx = JSON.parse(sessionStorage.getItem(KEY) || 'null'); } catch (e) { ctx = null; }
    function save() { try { sessionStorage.setItem(KEY, JSON.stringify(ctx)); } catch (e) {} }

    /** 지금 화면(프로필)의 게시물 칸들: 화면 순서대로 */
    function collect() {
        var as = document.querySelectorAll('a[href]'), ids = [], hrefs = {}, anchors = [];
        for (var i = 0; i < as.length; i++) {
            var a = as[i], path = a.pathname || '';
            var id = postId(path);
            if (!id || hrefs[id]) continue;
            ids.push(id);
            hrefs[id] = path;
            anchors.push(a);
        }
        return { ids: ids, hrefs: hrefs, anchors: anchors };
    }
    function remember(c) {
        var hrefs = (ctx && ctx.src === location.pathname && ctx.hrefs) || {};
        for (var k in c.hrefs) hrefs[k] = c.hrefs[k];
        ctx = { src: location.pathname, ids: c.ids, hrefs: hrefs };
        save();
    }

    // 프로필에서 게시물을 누르는 순간 순서를 기억 (누름 자체는 막지 않음)
    document.addEventListener('click', function (e) {
        if (!isProfile(location.pathname)) return;
        var a = e.target && e.target.closest ? e.target.closest('a[href]') : null;
        if (!a || !postId(a.pathname)) return;
        var c = collect();
        if (c.ids.length) remember(c);
    }, true);

    function curId() { return postId(location.pathname); }
    function index() {
        var id = curId();
        if (!ctx || !id || isProfile(location.pathname)) return -1;
        return ctx.ids.indexOf(id);
    }
    function active() { return index() >= 0; }
    function lifted() { try { return !!(window.__mybLift && window.__mybLift()); } catch (e) { return false; } }

    // ---------------------------------------------------------------- 화면 덮개·안내
    var cover = null, toastEl = null, toastT = 0;
    function bg() {
        var c = document.body ? getComputedStyle(document.body).backgroundColor : '';
        return !c || c === 'rgba(0, 0, 0, 0)' || c === 'transparent' ? '#fff' : c;
    }
    function showCover(text) {
        if (!cover) {
            cover = document.createElement('div');
            cover.id = 'myb-ig-cover';
        }
        cover.style.cssText = 'position:fixed;left:0;top:0;width:100vw;height:100vh;z-index:2147483646;' +
            'display:flex;align-items:center;justify-content:center;font:15px sans-serif;color:#888;background:' + bg();
        cover.textContent = text;
        if (!cover.isConnected) document.documentElement.appendChild(cover);
    }
    function hideCover() { if (cover && cover.parentNode) cover.parentNode.removeChild(cover); }
    function toast(msg) {
        if (!toastEl) {
            toastEl = document.createElement('div');
            toastEl.id = 'myb-ig-toast';
            toastEl.style.cssText = 'position:fixed;left:50%;bottom:90px;transform:translateX(-50%);z-index:2147483647;' +
                'background:rgba(30,30,30,.82);color:#fff;font:14px sans-serif;padding:9px 16px;border-radius:18px;pointer-events:none';
        }
        toastEl.textContent = msg;
        if (!toastEl.isConnected) document.documentElement.appendChild(toastEl);
        clearTimeout(toastT);
        toastT = setTimeout(function () { if (toastEl.parentNode) toastEl.parentNode.removeChild(toastEl); }, 1600);
    }

    // ---------------------------------------------------------------- 넘기기
    var nav = null; // {want, auto, fromId, t0, phase, loading, lenBefore, phaseAt}
    var NAV_MAX_MS = 9000;

    function go(dir, auto) {
        if (nav) return;
        var i = index();
        if (i < 0) return;
        var w = i + dir;
        if (w < 0) {
            if (!auto) toast('첫 게시물이에요');
            return;
        }
        nav = { want: w, auto: !!auto, fromId: curId(), t0: now(), phase: 'back', phaseAt: now(), loading: 0, lenBefore: 0 };
        showCover(dir > 0 ? '다음 게시물…' : '이전 게시물…');
        navStart();
        history.back();
    }

    function hrefOf(i) { return ctx && ctx.ids[i] ? ctx.hrefs[ctx.ids[i]] : null; }
    function direct(path) {
        // 프로필로 못 돌아갔거나 칸을 못 찾음 → 주소로 바로 (페이지를 새로 불러옴, 목록은 sessionStorage에 남음)
        nav = null;
        if (path) location.href = path;
        else hideCover();
    }
    function setPhase(p) { nav.phase = p; nav.phaseAt = now(); }

    // 150ms 감시는 넘기는 동안(nav가 있을 때)만 돎: go()에서 시작, nav가 끝나면(null) 다음 차례에 멈춤
    var navTimer = 0;
    function navStart() { if (!navTimer) navTimer = setInterval(navTick, 150); }
    function navTick() {
        if (!nav) {
            clearInterval(navTimer);
            navTimer = 0;
            return;
        }
        var t = now(), path = location.pathname;
        if (t - nav.t0 > NAV_MAX_MS) return direct(hrefOf(nav.want));
        if (nav.phase === 'back') {
            if (ctx && path === ctx.src) {
                setPhase('find');
            } else if (t - nav.phaseAt > 1500) {
                // 뒤에 프로필이 없음 (주소로 직접 연 게시물 등)
                if (nav.want < ctx.ids.length) return direct(hrefOf(nav.want));
                nav = null;
                hideCover();
                if (postId(path) === null) history.forward();
            }
            return;
        }
        if (nav.phase === 'find') {
            if (path !== ctx.src) return;
            var c = collect();
            if (!c.ids.length) {
                if (t - nav.phaseAt > 3000) return direct(hrefOf(nav.want));
                return;
            }
            remember(c);
            if (nav.want < c.ids.length) {
                var a = c.anchors[nav.want];
                try { a.scrollIntoView({ block: 'center' }); } catch (e) {}
                setPhase('open');
                a.click();
                return;
            }
            // 목록 끝: 아래로 내려 더 불러오기
            if (!nav.loading) {
                nav.loading = t;
                nav.lenBefore = c.ids.length;
                window.scrollTo(0, Math.max(document.documentElement.scrollHeight, document.body ? document.body.scrollHeight : 0));
            } else if (c.ids.length > nav.lenBefore) {
                nav.loading = 0; // 더 생김 → 다음 차례에 누름
            } else if (t - nav.loading > 2500) {
                if (nav.auto) {
                    // 진짜 끝 → 첫 게시물부터 다시
                    nav.want = 0;
                    nav.loading = 0;
                    window.scrollTo(0, 0);
                } else {
                    toast('마지막 게시물이에요');
                    setPhase('return');
                    history.forward();
                }
            }
            return;
        }
        if (nav.phase === 'open') {
            if (postId(path) && postId(path) === ctx.ids[nav.want]) {
                nav = null;
                slide = null;
                setTimeout(hideCover, 250); // 새 게시물이 그려질 틈
            } else if (t - nav.phaseAt > 2500) {
                direct(hrefOf(nav.want));
            }
            return;
        }
        if (nav.phase === 'return') {
            if (postId(path) === nav.fromId) {
                nav = null;
                hideCover();
            } else if (t - nav.phaseAt > 2000) {
                direct(ctx.hrefs[nav.fromId]);
            }
        }
    }

    // ---------------------------------------------------------------- 지금 보고 있는 사진·영상
    /** 화면에 실제로 보이는 넓이 (넘김 칸처럼 넘친 부분을 자르는 조상도 따짐) */
    function visibleArea(el) {
        var r = el.getBoundingClientRect();
        var l = Math.max(r.left, 0), tp = Math.max(r.top, 0), rt = Math.min(r.right, innerWidth), bt = Math.min(r.bottom, innerHeight);
        var e = el.parentElement;
        for (var n = 0; e && e !== document.body && n < 12; n++, e = e.parentElement) {
            var cs = getComputedStyle(e);
            if (cs.overflowX !== 'visible' || cs.overflowY !== 'visible') {
                var pr = e.getBoundingClientRect();
                l = Math.max(l, pr.left); tp = Math.max(tp, pr.top);
                rt = Math.min(rt, pr.right); bt = Math.min(bt, pr.bottom);
            }
        }
        return rt > l && bt > tp ? (rt - l) * (bt - tp) : 0;
    }
    function biggest(sel, minW, minH, root) {
        var els = (root || document).querySelectorAll(sel), best = null, ba = 0;
        for (var i = 0; i < els.length; i++) {
            var r = els[i].getBoundingClientRect();
            if (r.width < minW || r.height < minH) continue;
            var a = visibleArea(els[i]);
            if (a < r.width * r.height * 0.4) continue;
            if (a > ba) { ba = a; best = els[i]; }
        }
        return best;
    }
    function currentMedia() {
        // 폴드를 펴면 인스타그램이 넓은 화면용으로 바뀌어 게시물이 프로필 위 팝업(role=dialog)으로 뜸
        // → 뒤에 깔린 프로필 칸 사진을 고르지 않게 팝업 안부터 찾음
        var ds = document.querySelectorAll('[role="dialog"]');
        for (var i = ds.length - 1; i >= 0; i--) {
            var m = biggest('video', 150, 150, ds[i]) || biggest('img', 180, 150, ds[i]);
            if (m) return m;
        }
        return biggest('video', 150, 150) || biggest('img', 180, 150);
    }
    /** 여러 장 게시물의 '다음' 버튼 (사진·영상 위에 있는 것만) */
    function nextSlideButton(media) {
        if (!media) return null;
        var mr = media.getBoundingClientRect();
        var bs = document.querySelectorAll('button[aria-label], div[role="button"][aria-label]');
        for (var i = 0; i < bs.length; i++) {
            var lab = (bs[i].getAttribute('aria-label') || '').trim();
            if (lab !== '다음' && lab !== 'Next') continue;
            var r = bs[i].getBoundingClientRect();
            if (!r.width || !r.height) continue;
            var cx = (r.left + r.right) / 2, cy = (r.top + r.bottom) / 2;
            if (cx >= mr.left - 40 && cx <= mr.right + 40 && cy >= mr.top && cy <= mr.bottom) return bs[i];
        }
        return null;
    }

    // ---------------------------------------------------------------- 쓸어 넘기기
    var sw = null, hintedId = null;
    window.addEventListener('touchstart', function (e) {
        sw = null;
        touchUntil = now() + 2000;
        touching = true;
        if (nav || lifted() || e.touches.length !== 1) return;
        // 2.0.48 — 프로필에서 열지 않은 게시물(피드·검색·공유 링크·앱 재시작 뒤)은 다음 게시물을 모른다.
        //   그때 사진 위를 위아래로 쓸면 스크롤은 그대로 두고 왜 안 넘어가는지 한 번 알려 준다 (hint).
        var hint = !active();
        if (hint && (!curId() || isProfile(location.pathname))) return;
        var t = e.touches[0], m = currentMedia();
        if (!m) return;
        var r = m.getBoundingClientRect();
        if (t.clientX < r.left || t.clientX > r.right || t.clientY < r.top || t.clientY > r.bottom) return;
        sw = { x: t.clientX, y: t.clientY, dir: null, hint: hint };
    }, { capture: true, passive: true });
    window.addEventListener('touchmove', function (e) {
        if (!sw) return;
        if (e.touches.length !== 1) { sw = null; return; }
        var t = e.touches[0], dx = t.clientX - sw.x, dy = t.clientY - sw.y;
        if (!sw.dir && (Math.abs(dx) > 10 || Math.abs(dy) > 10)) sw.dir = Math.abs(dy) > Math.abs(dx) * 1.2 ? 'v' : 'h';
        if (sw.dir === 'v' && !sw.hint && e.cancelable) e.preventDefault(); // 사진·영상 위 위아래 쓸기는 스크롤 대신 넘기기
    }, { capture: true, passive: false });
    function touchEnd(e) {
        touching = false;
        touchUntil = now() + 2000;
        var s = sw;
        sw = null;
        if (!s || s.dir !== 'v' || !e.changedTouches || !e.changedTouches.length) return;
        var dy = e.changedTouches[0].clientY - s.y;
        if (Math.abs(dy) < 60) return;
        if (s.hint) {   // 넘길 목록이 없음 — 게시물마다 한 번만 알려 준다 (2.0.48)
            if (hintedId !== curId()) {
                hintedId = curId();
                toast('프로필에서 연 게시물만 위아래로 넘길 수 있어요');
            }
            return;
        }
        go(dy < 0 ? 1 : -1, false); // 손가락을 위로 = 다음(아래) 게시물
    }
    window.addEventListener('touchend', touchEnd, { capture: true, passive: true });
    window.addEventListener('touchcancel', function () { sw = null; touching = false; }, { capture: true, passive: true });

    // ---------------------------------------------------------------- 자동으로 다음 게시물 (⇊ 켜짐)
    var touching = false, touchUntil = 0, slide = null;
    function autoInfo() {
        try { return window.__mybAutoScrollInfo ? window.__mybAutoScrollInfo() : null; } catch (e) { return null; }
    }
    function photoMs(speed) {
        if (photoMsOverride) return photoMsOverride;
        return speed <= 60 ? 8000 : speed <= 130 ? 5000 : 3000;
    }
    function autoTick() {
        var info = autoInfo();
        if (!info || !info.on || nav || !active() || lifted()) { slide = null; return; }
        var t = now(), el = currentMedia();
        if (!el) return;
        var isV = el.tagName === 'VIDEO';
        if (!slide || slide.el !== el) {
            slide = { el: el, since: t, lastT: isV ? el.currentTime : 0, moved: t };
            return;
        }
        if (touching || t < touchUntil) {
            // 만지는 중이면 시간을 처음부터 (사용자 손과 싸우지 않게)
            slide.since = t;
            slide.moved = t;
            if (isV) slide.lastT = el.currentTime;
            return;
        }
        var done = false;
        if (isV) {
            var ct = el.currentTime, d = el.duration, last = slide.lastT;
            if (el.ended) done = true;
            else if (ct < last - 0.8 && (isFinite(d) && d > 0 ? last > d - 1.5 : ct < 1)) done = true; // 반복 재생으로 처음에 돌아감
            if (Math.abs(ct - last) > 0.01) slide.moved = t;
            else if (t - slide.moved > 12000) done = true; // 12초 동안 안 움직임(재생 안 됨) → 넘어감
            slide.lastT = ct;
        } else {
            done = t - slide.since >= photoMs(info.speed);
        }
        if (!done) return;
        // 여러 장 게시물: 영상 장이 끝나면 다음 장으로. 사진 장이면 나머지 장은 안 보고 바로 다음 게시물
        // (사용자 요청 #72 — 사진 여러 장을 다 넘겨 보여 주지 말 것)
        var nb = isV ? nextSlideButton(el) : null;
        if (nb) {
            nb.click(); // 여러 장 게시물: 다음 장
            slide = { el: null, since: t, lastT: 0, moved: t };
        } else {
            go(1, true);
        }
    }

    // 250ms 자동 넘김 감시는 ⇊(auto_scroll.js)가 켜져 있을 때만 돎: auto_scroll.js가 켜고 끌 때
    // window에 'myb-autoscroll' 신호를 보냄 → 여기서 시작·멈춤. 넣는 순간 이미 켜져 있으면 바로 시작.
    var autoTimer = 0;
    function autoSync() {
        var info = autoInfo();
        if (info && info.on) {
            if (!autoTimer) autoTimer = setInterval(autoTick, 250);
        } else if (autoTimer) {
            clearInterval(autoTimer);
            autoTimer = 0;
            slide = null;
        }
    }
    window.addEventListener('myb-autoscroll', autoSync);
    autoSync();

    window.__mybIgHold = function () { return !!nav || active(); };
    window.__mybIgPhotoMs = function (ms) { photoMsOverride = ms; };
    window.__mybIg = function () {
        return { active: active(), index: index(), count: ctx ? ctx.ids.length : 0, nav: nav ? nav.phase : null,
            navTimer: !!navTimer, autoTimer: !!autoTimer };
    };
})();
