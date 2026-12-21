// 인스타그램 돋보기(탐색, /explore) 격자를 1:1 정사각형 칸으로 (2.0.56, 사용자 요청 — 스크린샷 45922).
// 요즘 탐색 칸이 세로로 아주 길어서, 칸 높이를 폭과 같게 줄이고 사진·영상은 **자르지 않고 통째로 줄여** 넣는다
// (object-fit:contain — 사용자가 "잘리는 건 싫다"며 고름. 세로 사진이면 양옆이 빈다).
// 칸 = 게시물 링크(/p/·/reel/) 하나만 들고 폭이 같은 가장 바깥 조상. 칸 안 사진의 조상들은 높이를 내려놓고,
// 사진은 칸에 꽉 차는 상자(contain) — 그래서 인스타가 쓰는 비율 상자(padding-bottom·aspect-ratio)가 있어도 잘리지 않는다.
// 지킬 것: viewport는 건드리지 않는다(ig_fit·force_zoom 전용). HTML 문자열 금지(Trusted Types) — style만 바꾼다.
// 끄면(__mybIgExplore(false)) 바꾼 style을 모두 원래대로. 설정: 더보기 › 페이지 › 인스타 돋보기 1:1 (Prefs.IG_EXPLORE_FIT).
// 2.0.69 (사용자 — 스크린샷 45989): ① 칸 안 **영상(video)은 건드리지 않는다** — 인스타가 숨겨 둔 빈 영상을 펴 놓아
//   썸네일 위를 회색 ▶(WebView 기본 그림)가 덮었다. 사진(img)만 맞춘다. ② 칸 채우기 방식을 고른다:
//   __mybIgExplore(켜기, 꽉채우기) — 꽉 채우기(cover, 기본 — 어떤 영상인지 알아보게 좌우 꽉) / 전체 보이기(contain, 2.0.56 방식).
(function () {
    if (window.__mybIgExplore) return;
    var LINK = 'a[href*="/p/"],a[href*="/reel/"]';
    var on = false, timer = 0, obs = null, fill = true;
    var saved = [];   // [요소, 속성, 예전 값, 예전 important] — 끌 때 되돌리기

    function isExplore() {
        return /^\/explore(\/|$)/.test(location.pathname);
    }

    function set(el, prop, val) {
        if (!el.__mybSq) el.__mybSq = {};
        if (!(prop in el.__mybSq)) {
            el.__mybSq[prop] = 1;
            saved.push([el, prop, el.style.getPropertyValue(prop), el.style.getPropertyPriority(prop)]);
        }
        el.style.setProperty(prop, val, 'important');
    }

    function restore() {
        for (var i = saved.length - 1; i >= 0; i--) {
            var s = saved[i];
            if (s[2]) s[0].style.setProperty(s[1], s[2], s[3]);
            else s[0].style.removeProperty(s[1]);
            delete s[0].__mybSq;
            s[0].removeAttribute('data-myb-sq');
        }
        saved = [];
    }

    // 링크 하나만 들고 폭이 같은 가장 바깥 조상 = 격자 한 칸
    function tileOf(a) {
        var t = a, w = a.getBoundingClientRect().width;
        while (t.parentElement && t.parentElement !== document.body) {
            var p = t.parentElement;
            if (p.querySelectorAll(LINK).length !== 1) break;
            var pw = p.getBoundingClientRect().width;
            if (w > 0 && Math.abs(pw - w) > 2) break;
            if (w <= 0) w = pw;
            t = p;
        }
        return t;
    }

    function square(tile) {
        var w = Math.round(tile.getBoundingClientRect().width);
        if (w < 20) return;
        if (tile.getAttribute('data-myb-sq') === String(w)) return;   // 이미 이 폭으로 맞춤
        tile.setAttribute('data-myb-sq', String(w));
        set(tile, 'height', w + 'px');
        set(tile, 'min-height', '0px');
        set(tile, 'max-height', w + 'px');
        set(tile, 'aspect-ratio', 'auto');
        set(tile, 'padding-top', '0px');
        set(tile, 'padding-bottom', '0px');
        set(tile, 'position', 'relative');
        set(tile, 'overflow', 'hidden');
        var media = tile.querySelectorAll('img');   // 2.0.69: 영상은 빼고 사진만
        for (var i = 0; i < media.length; i++) {
            var m = media[i];
            // 사진과 칸 사이의 상자들 — 인스타의 비율 상자가 칸을 다시 길게 만들지 않게 높이를 내려놓는다
            for (var p = m.parentElement; p && p !== tile; p = p.parentElement) {
                set(p, 'position', 'static');
                set(p, 'height', 'auto');
                set(p, 'min-height', '0px');
                set(p, 'aspect-ratio', 'auto');
                set(p, 'padding-top', '0px');
                set(p, 'padding-bottom', '0px');
            }
            set(m, 'position', 'absolute');
            set(m, 'top', '0px');
            set(m, 'left', '0px');
            set(m, 'width', '100%');
            set(m, 'height', '100%');
            set(m, 'max-height', 'none');
            set(m, 'object-fit', fill ? 'cover' : 'contain');
        }
    }

    function run() {
        timer = 0;
        if (!on || !isExplore()) return;
        var links = document.querySelectorAll(LINK);
        for (var i = 0; i < links.length; i++) square(tileOf(links[i]));
    }

    function schedule() {
        if (!timer) timer = setTimeout(run, 120);
    }

    function start() {
        if (obs) return;
        // 새 칸이 붙을 때(스크롤해서 더 불러옴·SPA 이동)만 — style 변경은 childList가 아니라 되풀이되지 않는다
        obs = new MutationObserver(schedule);
        obs.observe(document.documentElement, {childList: true, subtree: true});
        window.addEventListener('resize', schedule);
    }

    function stop() {
        if (obs) obs.disconnect();
        obs = null;
        window.removeEventListener('resize', schedule);
        if (timer) clearTimeout(timer);
        timer = 0;
    }

    window.__mybIgExplore = function (v, f) {
        v = !!v;
        var nf = f === undefined ? fill : !!f;
        if (v === on && nf === fill) {
            if (on) schedule();
            return;
        }
        if (v === on && on) {
            // 채우기 방식만 바뀜 — 걸어 둔 것을 걷고 새 방식으로 다시
            fill = nf;
            restore();
            schedule();
            return;
        }
        fill = nf;
        on = v;
        if (on) {
            start();
            schedule();
        } else {
            stop();
            restore();
        }
    };
})();
