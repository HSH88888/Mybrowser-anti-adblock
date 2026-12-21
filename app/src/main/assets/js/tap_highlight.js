// 사진으로 된 커뮤니티 글(엠엘비파크·뽐뿌 등)을 스크롤할 때 이미지·이미지 링크가 파랗게 번쩍이는 것을 막는다 (2.0.25).
// - 전체 요소(`*`)가 아니라 **이미지/이미지 링크에만** -webkit-tap-highlight-color: transparent —
//   일반 글 링크의 눌림 표시는 그대로 둔다(눌렀다는 것이 보여야 한다).
// - `a:has(…)`는 지원하지 않는 웹뷰도 있다. 그때 한 규칙이 통째로 무시되지 않게 **규칙을 나눠** 넣는다
//   (같은 규칙 안에 못 읽는 선택자가 있으면 그 규칙 전체가 사라진다).
// - 두 번 넣어도 하나만 돎 · 화면을 통째로 다시 그리는 사이트에서 <head>가 새로 그려져도 한 번 더 붙인다.
(function () {
  if (window.__mybTapHi) return;
  window.__mybTapHi = 1;
  var ID = 'myb-tap-highlight';
  var CSS = 'img,picture,video,canvas,a img,a picture,a video,a canvas{' +
      '-webkit-tap-highlight-color:transparent !important}' +
      'a:has(img),a:has(picture),a:has(video),a:has(canvas){' +
      '-webkit-tap-highlight-color:transparent !important}';

  function ensure() {
    var head = document.head || document.documentElement;
    if (!head) return;
    var el = document.getElementById(ID);
    if (el && el.textContent === CSS) return;   // 이미 붙어 있음
    if (!el) {
      el = document.createElement('style');
      el.id = ID;
    }
    el.textContent = CSS;
    head.appendChild(el);
  }

  ensure();
  // 유튜브·인스타처럼 화면을 통째로 다시 그리는 사이트 — 잠깐 뒤 한 번만 더 확인한다 (타이머 하나)
  setTimeout(ensure, 1200);
})();
