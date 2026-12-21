/* 🎵 음장 효과 + 이퀄라이저 (2.0.75, SoundFx.java): window.__mybSoundFx(p, k, eq)
 *   p  = 효과 번호 (0 원음 · 1 영화관 · 2 콘서트홀 · 3 저음 강조 · 4 목소리 또렷 · 5 3D 넓게 · 6 밤 모드)
 *   k  = 강도 0~100
 *   eq = 7밴드 [60, 150, 400, 1k, 2.4k, 6k, 15k Hz] 각 -12 ~ +12 dB
 * 공유 소리 통로(audio_hub.js)의 '끼움 자리'에 아래 묶음을 끼운다. 원음 + 이퀄라이저 전부 0이면 빼서 그냥 통과.
 *
 *   in(스테레오로 맞춤·여유 감쇠) → EQ 7단 → 효과 음색 3단 → 넓히기(좌우) → [마른 소리 + 잔향(Convolver)] → 밤 모드 압축 → 안전 리미터 → out
 *
 * - 이 파일은 따로 떼어 낼 수 있다: 지우면 통로는 그냥 통과라 싱크 조절은 그대로 (SoundFx.java·Js 등록·제어창 알약 한 줄과 함께 지움).
 * - 값이 바뀌면 노드를 다시 만들지 않고 값만 부드럽게 바꾼다(딸깍 소리·쓰레기 방지). 잔향 응답은 처음 쓸 때 한 번 만든다(파일 없음).
 * - 리미터: 이퀄라이저를 올려도 소리가 찢어지지 않게 끝에 늘 있음 (수 ms 지연 — 싱크 막대로 맞출 수 있음).
 * - 확인: __mybSoundFxInfo() — p·k·eq·켜짐·통로 수·끼운 수.
 */
(function () {
    if (window.__mybSoundFx) return;
    var A = window.__mybAudio;
    var FREQS = [60, 150, 400, 1000, 2400, 6000, 15000];
    var EQ_MAX = 12;
    var p = 0, k = 0, eq = [0, 0, 0, 0, 0, 0, 0];
    var irCache = {};   // 컨텍스트별 잔향 응답 { 'room@48000': AudioBuffer }

    function active() {
        if (p > 0 && k > 0) return true;
        for (var i = 0; i < eq.length; i++) if (eq[i] !== 0) return true;
        return false;
    }
    function db(v) { return Math.pow(10, v / 20); }
    function clamp(v, lo, hi) { v = +v; if (!isFinite(v)) v = 0; return Math.max(lo, Math.min(hi, v)); }

    /** 잔향 응답 — 잡음에 지수 감쇠 (좌우 다른 잡음이라 넓게 들림), 코드로 만든다 */
    function ir(c, kind) {
        var key = kind + '@' + c.sampleRate;
        if (irCache[key]) return irCache[key];
        var sec = kind === 'hall' ? 2.6 : 1.1, decay = kind === 'hall' ? 2.2 : 4.5;
        var n = Math.floor(c.sampleRate * sec);
        var b = c.createBuffer(2, n, c.sampleRate);
        for (var ch = 0; ch < 2; ch++) {
            var d = b.getChannelData(ch);
            for (var i = 0; i < n; i++) {
                var t = i / n;
                d[i] = (Math.random() * 2 - 1) * Math.pow(1 - t, decay);
            }
        }
        irCache[key] = b;
        return b;
    }

    /** 통로 하나에 묶음 만들기 (한 번만) */
    function build(chn) {
        if (chn.__mybSfx) return chn.__mybSfx;
        var c = chn.ctx;
        var g = {};
        g.inG = c.createGain();
        g.inG.channelCount = 2;
        g.inG.channelCountMode = 'explicit';      // 모노 영상도 좌우 둘로 (넓히기가 한쪽으로 쏠리지 않게)
        g.inG.channelInterpretation = 'speakers';
        var last = g.inG;
        g.eq = [];
        for (var i = 0; i < FREQS.length; i++) {
            var f = c.createBiquadFilter();
            f.type = i === 0 ? 'lowshelf' : (i === FREQS.length - 1 ? 'highshelf' : 'peaking');
            f.frequency.value = FREQS[i];
            if (f.type === 'peaking') f.Q.value = 1.1;
            f.gain.value = 0;
            last.connect(f);
            last = f;
            g.eq.push(f);
        }
        g.low = c.createBiquadFilter(); g.low.type = 'lowshelf'; g.low.frequency.value = 110; g.low.gain.value = 0;
        g.mid = c.createBiquadFilter(); g.mid.type = 'peaking'; g.mid.frequency.value = 2800; g.mid.Q.value = 1.0; g.mid.gain.value = 0;
        g.high = c.createBiquadFilter(); g.high.type = 'highshelf'; g.high.frequency.value = 9000; g.high.gain.value = 0;
        last.connect(g.low); g.low.connect(g.mid); g.mid.connect(g.high);
        // 넓히기: L' = L·a + R·b, R' = R·a + L·b  (a = (1+w)/2, b = (1-w)/2, w = 1이면 그대로)
        g.split = c.createChannelSplitter(2);
        g.merge = c.createChannelMerger(2);
        g.ll = c.createGain(); g.rl = c.createGain(); g.rr = c.createGain(); g.lr = c.createGain();
        g.high.connect(g.split);
        g.split.connect(g.ll, 0); g.ll.connect(g.merge, 0, 0);
        g.split.connect(g.rl, 1); g.rl.connect(g.merge, 0, 0);
        g.split.connect(g.rr, 1); g.rr.connect(g.merge, 0, 1);
        g.split.connect(g.lr, 0); g.lr.connect(g.merge, 0, 1);
        // 마른 소리 + 잔향
        g.dry = c.createGain();
        g.wet = c.createGain(); g.wet.gain.value = 0;
        g.conv = c.createConvolver();
        g.mix = c.createGain();
        g.merge.connect(g.dry); g.dry.connect(g.mix);
        g.merge.connect(g.conv); g.conv.connect(g.wet); g.wet.connect(g.mix);
        g.irKind = '';
        // 밤 모드 압축 (꺼짐 = 문턱 0dB·비율 1 → 그대로)
        g.night = c.createDynamicsCompressor();
        g.night.threshold.value = 0; g.night.ratio.value = 1; g.night.knee.value = 12;
        g.night.attack.value = 0.003; g.night.release.value = 0.25;
        g.makeup = c.createGain();
        // 안전 리미터 (늘 켜짐)
        g.lim = c.createDynamicsCompressor();
        g.lim.threshold.value = -1.5; g.lim.knee.value = 0; g.lim.ratio.value = 20;
        g.lim.attack.value = 0.002; g.lim.release.value = 0.1;
        g.outG = c.createGain();
        g.mix.connect(g.night); g.night.connect(g.makeup); g.makeup.connect(g.lim); g.lim.connect(g.outG);
        chn.__mybSfx = g;
        return g;
    }

    function set(param, v, c) {
        try { param.setTargetAtTime(v, c.currentTime, 0.03); } catch (e) { try { param.value = v; } catch (x) {} }
    }

    /** 효과·강도·이퀄라이저 → 노드 값 */
    function tune(chn) {
        var c = chn.ctx, g = build(chn), s = k / 100;
        var low = 0, mid = 0, high = 0, w = 1, wet = 0, dry = 1, kind = '', th = 0, ratio = 1, makeup = 0;
        if (p === 1) { low = 5 * s; high = 2 * s; w = 1 + 0.6 * s; wet = 0.35 * s; kind = 'room'; }
        else if (p === 2) { low = 1 * s; w = 1 + 0.3 * s; wet = 0.55 * s; dry = 1 - 0.2 * s; kind = 'hall'; }
        else if (p === 3) { low = 10 * s; }
        else if (p === 4) { low = -4 * s; mid = 7 * s; high = 1 * s; }
        else if (p === 5) { w = 1 + 1.6 * s; wet = 0.12 * s; kind = 'room'; }
        else if (p === 6) { th = -20 - 20 * s; ratio = 2 + 10 * s; makeup = 6 * s; }
        // 올리는 쪽이 클수록 들어가는 소리를 조금 줄여 둔다 (리미터가 덜 일하게)
        var boost = Math.max(0, low, mid, high);
        for (var i = 0; i < eq.length; i++) boost = Math.max(boost, eq[i]);
        set(g.inG.gain, db(-0.5 * boost), c);
        for (var j = 0; j < g.eq.length; j++) set(g.eq[j].gain, eq[j] || 0, c);
        set(g.low.gain, low, c); set(g.mid.gain, mid, c); set(g.high.gain, high, c);
        var a = (1 + w) / 2, b = (1 - w) / 2;
        set(g.ll.gain, a, c); set(g.rr.gain, a, c); set(g.rl.gain, b, c); set(g.lr.gain, b, c);
        if (kind && g.irKind !== kind) {
            try { g.conv.buffer = ir(c, kind); g.irKind = kind; } catch (e) { wet = 0; }
        }
        set(g.wet.gain, kind ? wet : 0, c);
        set(g.dry.gain, dry, c);
        set(g.night.threshold, th, c); set(g.night.ratio, ratio, c);
        set(g.makeup.gain, db(makeup), c);
    }

    /** 통로 하나에 지금 설정 적용 (꺼짐이면 빼서 그냥 통과) */
    function apply(chn) {
        if (!A || !chn) return;
        if (!active()) {
            if (chn.insert && chn.__mybSfx && chn.insert.in === chn.__mybSfx.inG) A.setInsert(chn, null, null);
            return;
        }
        tune(chn);
        var g = chn.__mybSfx;
        if (!chn.insert || chn.insert.in !== g.inG) A.setInsert(chn, g.inG, g.outG);
    }

    function scan() {
        if (!A || !active()) return;
        var all = document.querySelectorAll('video,audio');
        for (var i = 0; i < all.length; i++) A.link(all[i]);   // 새로 연결되면 onLink → apply
        A.each(apply);
    }

    if (A) A.onLink(apply);

    ['loadedmetadata', 'play', 'playing'].forEach(function (t) {
        document.addEventListener(t, function (e) {
            if (!A || !active() || !e.target) return;
            if (t !== 'loadedmetadata') A.wake();
            A.link(e.target);
        }, true);
    });
    var lastWake = 0;
    function wake() {
        var t = Date.now();
        if (t - lastWake < 250) return;
        lastWake = t;
        if (!A || !active()) return;
        A.wake();
        scan();
    }
    ['touchend', 'click', 'pointerdown'].forEach(function (t) {
        try { document.addEventListener(t, wake, { passive: true }); } catch (e) { document.addEventListener(t, wake, false); }
    });

    window.__mybSoundFx = function (np, nk, neq) {
        p = Math.round(clamp(np, 0, 6));
        k = Math.round(clamp(nk, 0, 100));
        var out = [];
        for (var i = 0; i < FREQS.length; i++) out.push(Math.round(clamp(neq && neq[i], -EQ_MAX, EQ_MAX)));
        eq = out;
        if (!A) return false;
        if (active()) scan();
        else A.each(apply);
        return active();
    };
    window.__mybSoundFxInfo = function () {
        var n = 0, mine = 0;
        if (A) A.each(function (chn) {
            n++;
            if (chn.insert && chn.__mybSfx && chn.insert.in === chn.__mybSfx.inG) mine++;
        });
        return { p: p, k: k, eq: eq.slice(), on: active(), hub: !!A, chains: n, inserted: mine };
    };
})();
