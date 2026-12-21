/* 🎧 싱크 조절 (AvSync.java): window.__mybAvSync(ms) — -800ms ~ +500ms, 1ms 단위 (2.0.76: 왼쪽만 -800).
 * (1) ms > 0  = 소리 늦추기: 미디어 요소 → 공유 소리 통로(audio_hub.js — 2.0.75, 음장 효과와 같이 씀)의 DelayNode(최대 1.5초) → 스피커.
 * (2) ms < 0  = 소리 앞당기기(= 영상 프레임 늦추기): 블루투스 이어폰에서 소리가 영상보다 ~300ms 뒤로 밀릴 때
 *     입 모양을 맞추려고 **영상만** |ms|만큼 늦춘다 — requestVideoFrameCallback으로 받은 프레임을
 *     createImageBitmap으로 떠서 링 버퍼에 쌓고, |ms| 지난 프레임을 영상 바로 위 <canvas>에 그린다
 *     (pointer-events: none, 위치·크기·object-fit을 영상에 맞춤, 전체화면 포함).
 *     2.0.76: 캔버스는 영상 바로 뒤 형제·영상과 같은 층 — 사이트 자체 컨트롤(유튜브)을 가리지 않게.
 * (3) ms == 0  = 보정 안 함: DelayNode 지연 0 + 영상 캔버스·버퍼 전부 정리.
 * **소리가 사라지거나 화면이 까매지면 안 됨**
 *   - 교차 출처 미디어를 CORS 없이 Web Audio에 연결하면 무음 → safeSrc()가 확실할 때만 연결.
 *   - createImageBitmap·requestVideoFrameCallback 미지원/보안 오류면 skipped에 사유만 남기고 원본 영상 유지.
 *   - 지연만큼 프레임이 쌓이기 전에는 캔버스를 보이지 않음(까만 화면 방지).
 * - AudioContext가 'suspended'면 연결이 안 되므로 사용자 터치(touchend·click·pointerdown)에서 resume + scan.
 * - 메모리: 소비·폐기한 ImageBitmap은 반드시 close(). 일시정지·종료·ms>=0·DOM 이탈 때 캔버스 제거 + 전부 close().
 * - 한 번 연결한 요소는 되돌릴 수 없음 → ms=0이면 늦춤만 0으로.
 * - 확인: __mybAvSyncInfo() — ms·linked(소리)·vids(영상 캔버스)·open(살아 있는 ImageBitmap 수)·skipped.
 */
(function () {
    if (window.__mybAvSync) return;
    var MAX_S = 1.5;        // DelayNode 버퍼 (소리 늦추기 최대)
    var LIMIT = 500;        // 소리 늦추기 최대 (+500)
    var LIMIT_NEG = 800;    // 영상 늦추기 최대 (-800, 2.0.76 — 차 블루투스)
    var PAD = 400;          // 링 버퍼 여유 (ms)
    var MAX_FRAMES = 150;   // 링 버퍼 최대 장수 (메모리 상한)

    var ms = 0;             // 지금 값 (음수 = 영상 늦추기)
    var links = [], vids = [];
    // 건너뛴 사유는 통로와 같은 묶음에 (통로가 없으면 따로)
    var skipped = (window.__mybAudio && window.__mybAudio.skipped) || {};
    var openFrames = 0;     // 살아 있는 ImageBitmap 수 (닫지 않은 것 = 누수)

    function now() { return Date.now(); }
    function perf() { return (window.performance && performance.now) ? performance.now() : Date.now(); }

    /** 연결해도 소리가 안 사라지는 미디어인지 (확신 없으면 false, 아직 모르면 null) */
    function safeSrc(m) {
        var s = m.currentSrc || '';
        if (!s) return null; // 아직 불러오기 전 → 나중에 다시
        if (m.srcObject) return false;
        if (m.crossOrigin !== null && m.crossOrigin !== undefined && m.getAttribute('crossorigin') !== null) return true;
        try {
            var u = new URL(s, location.href);
            if (u.protocol === 'blob:') {
                // blob:https://www.youtube.com/… — 이 페이지가 만든 것만 (iframe·다른 출처가 만든 blob은 아님)
                return new URL(s.slice(5)).origin === location.origin;
            }
            if (u.protocol === 'data:') return false;
            return u.origin === location.origin;
        } catch (e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ (1) 소리 늦추기 (ms > 0)

    // 2.0.75: 소리는 공유 통로(audio_hub.js, window.__mybAudio)가 한 번만 잡는다 — 음장 효과와 같이 쓰기 위해.
    // 싱크는 통로의 delay 지연만 맡는다. 통로가 생기면(누가 먼저 잡았든) adopt로 내 목록에 넣고 지연을 맞춘다.
    var A = window.__mybAudio;
    function linked(m) { return m.__mybAv || null; }

    function adopt(ch) {
        if (!ch || ch.el.__mybAv) return;
        var l = ch.el.__mybAv = { el: ch.el, delay: ch.delay, at: now() };
        links.push(l);
        setDelay(l);
    }
    if (A) A.onLink(adopt);

    function attach(m) {
        if (!m || (m.tagName !== 'VIDEO' && m.tagName !== 'AUDIO')) return;
        var l = linked(m);
        if (l) { setDelay(l); return; }
        if (!(ms > 0)) return; // 0 이하(영상 늦추기 포함)면 소리는 건드리지 않음
        if (!A) { skipped['소리 통로 없음'] = 1; return; }
        A.link(m);   // 연결되면(지금이든 resume 뒤든) onLink → adopt. 위험한 미디어는 통로가 건너뜀(skipped)
    }
    function setDelay(l) {
        var v = ms > 0 ? Math.min(ms, MAX_S * 1000) / 1000 : 0;
        l.ms = Math.round(v * 1000);
        try { l.delay.delayTime.value = v; } catch (e) {}
    }
    function scan() {
        if (!(ms > 0)) return;
        var all = document.querySelectorAll('video,audio');
        for (var i = 0; i < all.length; i++) attach(all[i]);
    }

    // ------------------------------------------------------------------ (2) 영상 늦추기 (ms < 0)

    function delayMs() { return ms < 0 ? -ms : 0; }

    function vstate(m) {
        for (var i = 0; i < vids.length; i++) if (vids[i].el === m) return vids[i];
        return null;
    }

    function closeBuf(s) {
        for (var i = 0; i < s.buf.length; i++) {
            try { s.buf[i].bmp.close(); } catch (e) {}
            openFrames--;
        }
        s.buf.length = 0;
        if (openFrames < 0) openFrames = 0;
    }

    function dropCanvas(s) {
        if (s.cv) {
            try { if (s.cv.parentNode) s.cv.parentNode.removeChild(s.cv); } catch (e) {}
            s.cv = null;
        }
        s.g = null;
        s.shown = false;
        s.drawn = 0;
    }

    /** 캔버스·버퍼·콜백 전부 정리 (일시정지·종료·ms>=0·DOM 이탈) */
    function stopVideo(s) {
        s.on = false;
        s.gen = (s.gen || 0) + 1; // 아직 남아 있는 프레임 콜백·rAF를 무효로 (다시 켜도 한 가닥만 돌게)
        closeBuf(s);
        dropCanvas(s);
        if (s.raf) { try { cancelAnimationFrame(s.raf); } catch (e) {} s.raf = 0; }
    }

    /**
     * 캔버스 자리 (2.0.76) — **영상 바로 뒤 형제**로 붙이고 영상과 같은 층(z-index)에 둔다.
     * 예전(1.0.91~2.0.75)에는 body 맨 끝 + z-index 최대라 유튜브 자체 컨트롤(재생·건너뛰기·진행 막대)이
     * 캔버스 아래에 깔려 안 보였다 — 터치는 통과하니 '보이지 않는 버튼'이 눌려 "컨트롤이 이상하다"(사용자 제보).
     * 같은 틀 안 영상 바로 뒤면, 그 틀 위에 겹친 사이트 컨트롤은 원래대로 캔버스 위에 그려진다.
     * 전체화면도 영상이 전체화면 요소 안에 있으니 따로 다루지 않는다.
     */
    function place(s) {
        var cv = s.cv, v = s.el;
        if (!cv) return;
        if (!v.isConnected || !v.parentNode) { stopVideo(s); return; }
        if (cv.parentNode !== v.parentNode || cv.previousSibling !== v) {
            v.parentNode.insertBefore(cv, v.nextSibling);
        }
        var z = 'auto';
        var fit = 'fill';
        try {
            var vs = getComputedStyle(v);
            if (vs.zIndex && vs.zIndex !== 'auto') z = vs.zIndex;
            fit = vs.objectFit || 'fill';
        } catch (e) {}
        cv.style.zIndex = z;
        var r = v.getBoundingClientRect();
        // 절대 위치의 기준(offsetParent) 안쪽에서 영상과 같은 자리
        var op = cv.offsetParent, bx = 0, by = 0;
        var staticRoot = !op || ((op === document.body || op === document.documentElement)
            && getComputedStyle(op).position === 'static');
        if (staticRoot) {
            bx = -(window.scrollX || 0);
            by = -(window.scrollY || 0);
        } else {
            var orc = op.getBoundingClientRect();
            bx = orc.left + op.clientLeft - op.scrollLeft;
            by = orc.top + op.clientTop - op.scrollTop;
        }
        var left = r.left - bx, top = r.top - by;
        cv.style.left = left + 'px';
        cv.style.top = top + 'px';
        cv.style.width = Math.max(0, r.width) + 'px';
        cv.style.height = Math.max(0, r.height) + 'px';
        cv.style.objectFit = fit === 'none' ? 'fill' : fit;
        if (r.width < 2 || r.height < 2) { cv.style.display = 'none'; return; }
        if (!s.shown) return;
        cv.style.display = 'block';
        // 조상의 transform 등으로 기준이 어긋나면 실제 자리를 재서 한 번 바로잡는다
        var cr = cv.getBoundingClientRect();
        var dx = r.left - cr.left, dy = r.top - cr.top;
        if (Math.abs(dx) > 0.5 || Math.abs(dy) > 0.5) {
            cv.style.left = (left + dx) + 'px';
            cv.style.top = (top + dy) + 'px';
        }
    }

    function canvasFor(s) {
        if (s.cv) return s.cv;
        var v = s.el;
        if (!v.parentNode) return null;
        var cv = document.createElement('canvas');
        cv.setAttribute('data-myb-avcanvas', '1');
        // 2.0.76: z-index 최대·body 끝이 아니라 영상 바로 뒤, 영상과 같은 층 (place)
        cv.style.cssText = 'position:absolute;left:0;top:0;margin:0;padding:0;border:0;pointer-events:none;'
            + 'display:none;background:transparent;';
        v.parentNode.insertBefore(cv, v.nextSibling);
        s.cv = cv;
        s.g = null;
        s.shown = false;
        place(s);
        return cv;
    }

    /** 지연 + 여유보다 오래된 프레임은 닫아 버린다 (메모리) */
    function trim(s) {
        var keep = delayMs() + PAD + 600;
        var t = perf();
        while (s.buf.length > 2 && (s.buf.length > MAX_FRAMES || s.buf[0].at < t - keep)) {
            try { s.buf.shift().bmp.close(); } catch (e) {}
            openFrames--;
        }
        if (openFrames < 0) openFrames = 0;
    }

    /** 비디오에서 프레임을 떠서 링 버퍼에 (프레임이 올 때마다 하나) */
    function capture(s, gen) {
        if (gen !== s.gen || !s.on || !(ms < 0)) return;
        var v = s.el;
        if (!v.isConnected) { stopVideo(s); return; }
        if (v.paused || v.ended) { stopVideo(s); return; }
        if (!v.videoWidth) { schedule(s, gen); return; } // 아직 프레임이 없음 → 다음 프레임에
        try {
            var p = createImageBitmap(v);
            if (p && p.then) p.then(function (bmp) {
                if (gen !== s.gen || !s.on || !(ms < 0)) { try { bmp.close(); } catch (e) {} return; }
                s.buf.push({ bmp: bmp, at: perf() });
                openFrames++;
                trim(s);
            }, function () {}); // 프레임을 못 뜸 → 조용히 (원본 영상 그대로)
        } catch (e) {
            // 보안 오류(교차 출처)·미지원 → 화면은 원본 그대로 두고 사유만 남김
            skipped['영상 늦추기 실패: ' + ((e && e.name) || 'error')] = 1;
            stopVideo(s);
            return;
        }
        schedule(s, gen);
    }

    function schedule(s, gen) {
        var v = s.el;
        if (gen !== s.gen || !s.on) return;
        if (typeof v.requestVideoFrameCallback === 'function') {
            s.rvfc = v.requestVideoFrameCallback(function () { capture(s, gen); });
        }
    }

    /** |ms| 지난 프레임을 캔버스에 그린다 (쌓이기 전에는 캔버스를 보이지 않음) */
    function render(s) {
        if (!s.on || !(ms < 0)) return;
        if (!s.el.isConnected) { stopVideo(s); return; }
        var want = perf() - delayMs();
        var pick = null;
        for (var i = s.buf.length - 1; i >= 0; i--) {
            if (s.buf[i].at <= want) { pick = s.buf[i]; break; }
        }
        if (!pick) return; // 아직 지연만큼 프레임이 안 쌓임 → 원본 그대로
        var cv = s.cv || canvasFor(s);
        if (!cv) return;
        if (!s.g) { try { s.g = cv.getContext('2d'); } catch (e) { s.g = null; } }
        if (!s.g) return;
        var w = s.el.videoWidth || 1, h = s.el.videoHeight || 1;
        if (cv.width !== w || cv.height !== h) { cv.width = w; cv.height = h; }
        try { s.g.drawImage(pick.bmp, 0, 0, w, h); } catch (e) { return; }
        s.drawn++;
        if (!s.shown) { s.shown = true; cv.style.display = 'block'; }
        if (s.drawn % 15 === 0) place(s); // 영상이 움직이거나 화면이 바뀌어도 따라가게
    }

    function loop(s, gen) {
        if (gen !== s.gen || !s.on) return;
        render(s);
        if (gen !== s.gen || !s.on) return;
        try { s.raf = requestAnimationFrame(function () { loop(s, gen); }); } catch (e) { s.raf = 0; }
    }

    /** 이 영상의 프레임을 늦춰 그리기 시작 (같은 출처/MSE만 · 미지원이면 skipped) */
    function startVideo(v) {
        if (!(ms < 0) || !v || v.tagName !== 'VIDEO') return;
        if (!v.isConnected) return;
        var ok = safeSrc(v);
        if (ok === null) return;                 // 아직 불러오기 전 → loadedmetadata에서
        if (ok !== true) { skipped['영상 늦추기 못 함(출처): ' + (v.currentSrc || '').slice(0, 60)] = 1; return; }
        if (typeof v.requestVideoFrameCallback !== 'function' || typeof window.createImageBitmap !== 'function') {
            skipped['영상 늦추기 미지원: requestVideoFrameCallback/createImageBitmap'] = 1;
            return;
        }
        var s = vstate(v);
        if (!s) { s = { el: v, buf: [], on: false, drawn: 0, cv: null, g: null, shown: false, raf: 0, rvfc: 0, gen: 0 }; vids.push(s); }
        if (s.on) return;
        if (v.paused || v.ended) return;          // 재생이 시작되면 'play'에서
        s.on = true;
        s.gen = (s.gen || 0) + 1;
        capture(s, s.gen);
        loop(s, s.gen);
    }

    function scanVideos() {
        if (!(ms < 0)) return;
        var all = document.querySelectorAll('video');
        for (var i = 0; i < all.length; i++) startVideo(all[i]);
    }

    // ------------------------------------------------------------------ 페이지 알림

    ['loadedmetadata', 'play', 'playing'].forEach(function (t) {
        document.addEventListener(t, function (e) {
            var m = e.target;
            if (!m) return;
            if (ms > 0 || linked(m)) {
                if (A && t !== 'loadedmetadata') A.wake();
                attach(m);
            }
            if (ms < 0) startVideo(m);
        }, true);
    });
    ['pause', 'ended', 'emptied'].forEach(function (t) {
        document.addEventListener(t, function (e) {
            var s = e.target ? vstate(e.target) : null;
            if (s) stopVideo(s); // 일시정지·종료 → 캔버스 제거 + 버퍼 close (원본 영상)
        }, true);
    });

    // AudioContext가 suspended면 연결이 안 됨 → 사용자 터치에서 resume + 대기 중인 미디어 scan
    var lastWake = 0;
    function wake() {
        var t = now();
        if (t - lastWake < 250) return;
        lastWake = t;
        if (ms > 0) {
            if (A) A.wake();
            scan();
        }
        if (ms < 0) scanVideos();
    }
    ['touchend', 'click', 'pointerdown'].forEach(function (t) {
        try { document.addEventListener(t, wake, { passive: true }); } catch (e) { document.addEventListener(t, wake, false); }
    });

    // 화면 회전·스크롤·전체화면에서도 캔버스가 영상 위에 있게
    ['resize', 'scroll', 'fullscreenchange'].forEach(function (t) {
        window.addEventListener(t, function () {
            for (var i = 0; i < vids.length; i++) if (vids[i].cv) place(vids[i]);
        }, true);
    });

    // ------------------------------------------------------------------ 앱에서 부르는 함수

    window.__mybAvSync = function (v) {
        v = +v;
        if (!isFinite(v)) v = 0;
        ms = Math.max(-LIMIT_NEG, Math.min(LIMIT, Math.round(v)));
        for (var i = 0; i < links.length; i++) setDelay(links[i]); // 0·음수면 지연 0
        if (ms > 0) {
            for (var k = 0; k < vids.length; k++) stopVideo(vids[k]); // 영상 늦추기였다면 정리
            scan();
        } else if (ms < 0) {
            scanVideos();
        } else {
            for (var j = 0; j < vids.length; j++) stopVideo(vids[j]);
        }
        return ms;
    };
    window.__mybAvSyncInfo = function () {
        var out = [];
        for (var i = 0; i < vids.length; i++) {
            var s = vids[i];
            if (!s.on) continue;
            out.push({ id: s.el.id || s.el.tagName, canvas: !!s.cv, shown: !!s.shown, drawn: s.drawn, buffer: s.buf.length });
        }
        return {
            ms: ms, vms: delayMs(), state: (A && A.peek()) ? A.peek().state : 'none',
            linked: links.map(function (l) { return { id: l.el.id || l.el.tagName, delay: l.ms, node: Math.round(l.delay.delayTime.value * 1000) }; }),
            vids: out, open: openFrames,
            canvases: document.querySelectorAll('canvas[data-myb-avcanvas]').length,
            skipped: Object.keys(skipped)
        };
    };
})();
