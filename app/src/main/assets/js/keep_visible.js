// 백그라운드 재생 켬일 때: 앱이 뒤로 가도 사이트가 화면을 보고 있다고 여기게 함
(function () {
  if (window.__mybKV) return;
  window.__mybKV = 1;
  try {
    var D = Document.prototype;
    Object.defineProperty(D, 'hidden', {
      get: function () {
        return false;
      },
      configurable: true,
    });
    Object.defineProperty(D, 'webkitHidden', {
      get: function () {
        return false;
      },
      configurable: true,
    });
    Object.defineProperty(D, 'visibilityState', {
      get: function () {
        return 'visible';
      },
      configurable: true,
    });
    Object.defineProperty(D, 'webkitVisibilityState', {
      get: function () {
        return 'visible';
      },
      configurable: true,
    });
  } catch (e) {}
  ['visibilitychange', 'webkitvisibilitychange', 'pagehide'].forEach(function (t) {
    window.addEventListener(
      t,
      function (e) {
        e.stopImmediatePropagation();
      },
      true,
    );
  });
})();
