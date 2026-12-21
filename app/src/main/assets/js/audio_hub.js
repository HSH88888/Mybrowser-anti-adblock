/* 🔊 소리 통로 (2.0.75) — window.__mybAudio
 * 영상 하나의 소리는 createMediaElementSource로 '한 번만' 잡을 수 있다(두 번째는 오류). 그래서 싱크 조절(av_sync.js)과
 * 음장 효과(sound_fx.js)가 따로 잡으면 나중 것이 멈춘다 → 이 파일 하나가 잡고, 두 기능은 같은 통로를 나눠 쓴다.
 *
 *   미디어 → src → fxIn ─(끼움 자리: 기본은 바로 연결)→ fxOut → delay(싱크) → 스피커
 *
 * - 음장 효과는 setInsert(ch, 들어갈 노드, 나올 노드)로 fxIn과 fxOut 사이에 끼우고, null이면 바로 연결로 되돌린다.
 *   음장 효과 파일을 통째로 지워도 이 통로는 '그냥 통과'라서 싱크 조절은 그대로 돈다.
 * - 싱크 조절은 ch.delay의 지연만 바꾼다 (0 = 늦춤 없음).
 * - **소리가 사라지면 안 됨**: 교차 출처 미디어를 CORS 없이 Web Audio에 연결하면 무음 → safeSrc()가 확실할 때만 연결
 *   (이 페이지가 만든 blob:(유튜브·인스타 MSE) · 같은 출처 · crossorigin 속성). 다른 출처·data:·srcObject는 건너뜀.
 * - AudioContext가 멈춰 있으면 연결하지 않고 resume을 기다린다 → 되면 그때 연결하고 onLink로 알린다.
 * - 새 통로가 생기면 onLink에 등록한 함수(싱크·음장)를 모두 부른다 — 누가 먼저 잡았든 둘 다 자기 설정을 얹는다.
 * - 확인: __mybAudioInfo() — state·통로 수·끼움 여부·skipped.
 */
(function () {
    if (window.__mybAudio) return;
    var MAX_DELAY_S = 1.5;      // 싱크 소리 늦추기 최대 (av_sync.js와 같은 값)
    var ctx = null, chains = [], listeners = [], skipped = {};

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

    function getCtx() {
        if (ctx) return ctx;
        var AC = window.AudioContext || window.webkitAudioContext;
        if (!AC) return null;
        try { ctx = new AC(); } catch (e) { ctx = null; }
        // 연결한 영상이 재생 중인데 컨텍스트가 멈추면(소리 안 남) 바로 다시 깨움
        if (ctx) ctx.onstatechange = function () {
            if (ctx.state === 'running' || ctx.state === 'closed') return;
            for (var i = 0; i < chains.length; i++) {
                if (!chains[i].el.paused) { try { ctx.resume(); } catch (e) {} return; }
            }
        };
        return ctx;
    }

    function notify(ch) {
        for (var i = 0; i < listeners.length; i++) {
            try { listeners[i](ch); } catch (e) {}
        }
    }

    /** 미디어의 통로 — 없으면 만든다. 못 만들면(아직 모름·위험·멈춘 컨텍스트) null */
    function link(m) {
        if (!m || (m.tagName !== 'VIDEO' && m.tagName !== 'AUDIO')) return null;
        if (m.__mybChain) return m.__mybChain;
        var ok = safeSrc(m);
        if (ok === null) return null;
        if (!ok) { skipped[m.currentSrc.slice(0, 80)] = 1; return null; }
        var c = getCtx();
        if (!c) return null;
        if (c.state !== 'running') {
            // 멈춘 컨텍스트에는 연결하지 않음 → resume이 되면 그때 (만들어지면 onLink로 알림)
            try { c.resume().then(function () { if (c.state === 'running') link(m); }, function () {}); } catch (e) {}
            return null;
        }
        var ch;
        try {
            var src = c.createMediaElementSource(m);
            var fxIn = c.createGain(), fxOut = c.createGain();
            var delay = c.createDelay(MAX_DELAY_S);
            src.connect(fxIn);
            fxIn.connect(fxOut);          // 끼움 자리 — 기본은 그냥 통과
            fxOut.connect(delay);
            delay.connect(c.destination);
            ch = m.__mybChain = { el: m, ctx: c, src: src, fxIn: fxIn, fxOut: fxOut, delay: delay, insert: null, at: Date.now() };
            chains.push(ch);
        } catch (e) {
            skipped['연결 실패: ' + (e && e.name)] = 1;
            return null;
        }
        notify(ch);
        return ch;
    }

    /** fxIn과 fxOut 사이에 끼우기 (inNode·outNode가 null이면 바로 연결로) */
    function setInsert(ch, inNode, outNode) {
        if (!ch) return;
        try { ch.fxIn.disconnect(); } catch (e) {}
        if (ch.insert && ch.insert.out) { try { ch.insert.out.disconnect(); } catch (e) {} }
        if (inNode && outNode) {
            try {
                ch.fxIn.connect(inNode);
                outNode.connect(ch.fxOut);
                ch.insert = { in: inNode, out: outNode };
                return;
            } catch (e) {
                skipped['끼우기 실패: ' + (e && e.name)] = 1;
            }
        }
        // 비우기 또는 실패 → 바로 연결 (소리가 끊기지 않게)
        try { ch.fxIn.connect(ch.fxOut); } catch (e) {}
        ch.insert = null;
    }

    window.__mybAudio = {
        safeSrc: safeSrc,
        link: link,
        setInsert: setInsert,
        /** 새 통로가 생길 때마다 불릴 함수 등록 (이미 있는 통로에도 한 번씩 부름) */
        onLink: function (fn) {
            listeners.push(fn);
            for (var i = 0; i < chains.length; i++) { try { fn(chains[i]); } catch (e) {} }
        },
        each: function (fn) { for (var i = 0; i < chains.length; i++) fn(chains[i]); },
        /** 지금 컨텍스트 (없으면 만들지 않고 null) */
        peek: function () { return ctx; },
        /** 멈춰 있으면 깨우기 (사용자 터치에서) */
        wake: function () { if (ctx && ctx.state === 'suspended') { try { ctx.resume(); } catch (e) {} } },
        skipped: skipped
    };
    window.__mybAudioInfo = function () {
        return {
            state: ctx ? ctx.state : 'none',
            chains: chains.length,
            inserted: chains.filter(function (c) { return !!c.insert; }).length,
            skipped: Object.keys(skipped)
        };
    };
})();
