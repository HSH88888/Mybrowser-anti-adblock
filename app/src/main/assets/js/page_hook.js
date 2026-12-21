// 모든 페이지: 영상·소리 재생 상태를 앱에 알림 (백그라운드 재생 알림, 주소창 옆 전체화면 버튼용) → MyBrowser.mediaState
// 앱은 페이지가 다 뜬 뒤(onPageFinished)에 넣으므로, 그 전에 이미 시작된 재생(유튜브 자동재생 등)은 'play'를 놓침
// → 넣는 순간 지금 상태를 한 번 바로 알림 (다시 넣어도 그때마다 한 번). iframe 속 영상은 못 봄 → 앱의 AudioWatch가 소리로 봄
(function () {
  if (window.__myb) {
    if (window.__mybRep) window.__mybRep(true);
    return;
  }
  window.__myb = 1;
  var rt = 0;
  function now() {
    var p = false;
    document.querySelectorAll('video,audio').forEach(function (m) {
      if (m.paused || m.ended) return;
      if (m.tagName === 'VIDEO' && m.muted && m.getBoundingClientRect) {
        var r = m.getBoundingClientRect();
        if (r.width < 20 || r.height < 20 || r.bottom <= 0 || r.top >= innerHeight || r.right <= 0 || r.left >= innerWidth) return;
      }
      p = true;
    });
    MyBrowser.mediaState(p, document.title || '');
  }
  function rep(at) {
    clearTimeout(rt);
    if (at === true) return now();
    rt = setTimeout(now, 150);
  }
  window.__mybRep = rep;
  ['play', 'playing', 'pause', 'ended', 'emptied'].forEach(function (t) {
    document.addEventListener(t, rep, true);
  });
  rep(true);
})();
