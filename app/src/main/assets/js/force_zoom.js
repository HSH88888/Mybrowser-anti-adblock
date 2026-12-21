// 손가락 확대 허용 (크롬의 '강제 확대' 같은 기능): 사이트가 막아 둔 확대(user-scalable=no, maximum-scale=1)를 풀어 줌
// 사이트가 나중에 다시 막아도(인스타그램처럼 화면이 바뀔 때) 감시해서 또 풀어 줌
// 2.0.51 — 잠금(0.5초에 6번) 뺌: 원인이던 '손가락으로 축소'가 없어졌고, 잠금이 인스타 화면 폭 고정을 방해했다
(function () {
  if (window.__mybZoom) return;
  window.__mybZoom = 1;
  function fix() {
    var ms = document.querySelectorAll('meta[name="viewport"]');
    for (var i = 0; i < ms.length; i++) {
      var c = ms[i].getAttribute('content') || '';
      if (/user-scalable\s*=\s*yes/i.test(c) && /maximum-scale\s*=\s*10\b/i.test(c)) continue;
      // 사이트가 확대를 막아 둔 경우(user-scalable=no·maximum-scale≤1)는 원래 축소도 안 되던 페이지 →
      // 막기를 풀면서 minimum-scale이 없으면 initial-scale(없으면 1)로 넣어 둠. 안 넣으면 넓은 요소가 하나만 생겨도
      // 화면 전체가 저절로 작아짐(축소 맞춤 — 인스타그램에서 크기가 볼 때마다 달라 보이던 원인 중 하나, 테스트로 재현)
      var mx = /maximum-scale\s*=\s*([\d.]+)/i.exec(c);
      var blocked = /user-scalable\s*=\s*(no|0)\b/i.test(c) || (mx && parseFloat(mx[1]) <= 1);
      var n = c
        .replace(/\s*(user-scalable|maximum-scale)\s*=\s*[^,;]*[,;]?/gi, '')
        .replace(/[,;\s]+$/, '');
      if (blocked && !/minimum-scale\s*=/i.test(n)) {
        var ini = /initial-scale\s*=\s*([\d.]+)/i.exec(n);
        n = (n ? n + ', ' : '') + 'minimum-scale=' + (ini ? ini[1] : '1');
      }
      ms[i].setAttribute('content', (n ? n + ', ' : '') + 'maximum-scale=10, user-scalable=yes');
    }
  }

  // 인스타그램 전용: 릴스 영상 위에서만 touch-action을 풀어 핀치 확대를 허용한다.
  // (* 전체에 걸면 탐색/서치 모달 팝업의 touch-action:none까지 깨져 뒤 배경이 스크롤되는 부작용이 생긴다)
  if (/(^|\.)instagram\.com$/i.test(location.hostname || '')) {
    if (!document.getElementById('__mybIgZoomTouch')) {
      var st = document.createElement('style');
      st.id = '__mybIgZoomTouch';
      st.textContent = 'video{touch-action:pan-x pan-y pinch-zoom!important;}';
      (document.head || document.documentElement).appendChild(st);
    }
    var passPinch = function (e) {
      if (e.touches && e.touches.length >= 2) e.stopPropagation();
    };
    document.addEventListener('touchstart', passPinch, { capture: true, passive: true });
    document.addEventListener('touchmove', passPinch, { capture: true, passive: true });
  }

  fix();
  new MutationObserver(fix).observe(document.documentElement, {
    subtree: true,
    childList: true,
    attributes: true,
    attributeFilter: ['content'],
  });
})();
