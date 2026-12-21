/* 웹페이지 다크 모드 (WebDarkMode.java): window.__mybWebDark(on)
 * - 흰 바탕·어두운 글자를 뒤집어 어두운 바탕·밝은 글자로 만든다 (CSS filter 방식).
 *   html에는 invert(0.92) + hue-rotate(180deg): 0.92라서 흰 바탕이 완전 검정이 아니라 살짝 밝은 회색이 되고
 *   (회색 테두리·구분선이 살아남음), hue-rotate로 파랑·초록 같은 색의 느낌을 원래대로 돌려 놓는다.
 *   사진·영상·캔버스·SVG는 한 번 더 거꾸로 뒤집어 **원래 색 그대로** 보이게 한다.
 * - 앱 테마가 다크이고 안드로이드 13 이상이면 앱이 웹뷰의 알고리즘 다크(setAlgorithmicDarkeningAllowed)만
 *   켜고 이 스크립트는 쓰지 않는다 (사진·영상 왜곡이 아예 없는 방식). 어느 쪽을 쓸지는 WebDarkMode.Pure가 정한다.
 * - 두 번 넣어도 하나만 돎. 끄면 넣었던 스타일만 지운다 (페이지를 다시 읽지 않아도 바로 풀림).
 * - 확인용: window.__mybWebDarkInfo() → true/false
 */
(function () {
    if (window.__mybWebDark) return;
    var ID = 'myb-web-dark-style';
    var CSS =
        'html{filter:invert(0.92) hue-rotate(180deg)!important;}' +
        'html img,html video,html picture,html canvas,html svg,' +
        'html [style*="background-image"]{filter:invert(1) hue-rotate(180deg)!important;}';

    function styleEl() {
        return document.getElementById(ID);
    }

    function ensure() {
        var st = styleEl();
        if (!st) {
            st = document.createElement('style');
            st.id = ID;
            (document.head || document.documentElement).appendChild(st);
        }
        if (st.textContent !== CSS) st.textContent = CSS;
        return st;
    }

    window.__mybWebDark = function (on) {
        if (on) {
            ensure();
            return true;
        }
        var st = styleEl();
        if (st && st.parentNode) st.parentNode.removeChild(st);
        return false;
    };

    window.__mybWebDarkInfo = function () {
        return !!styleEl();
    };
})();
