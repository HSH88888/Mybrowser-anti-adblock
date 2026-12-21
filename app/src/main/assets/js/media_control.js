// 알림창·잠금화면·이어폰 버튼 → 페이지 영상·소리 재생/일시정지 (window.__mybMedia('pause' | 'play'))
// 일시정지할 때 멈춘 것만 표시해 두고(__mybp), 재생할 때 그것들만 다시 틂. 표시가 없으면 첫 번째 것을 틂
(function () {
  if (window.__mybMedia) return;
  function play(m) {
    var p = m.play();
    if (p && p.catch) p.catch(function () {});
  }
  window.__mybMedia = function (cmd) {
    var ms = document.querySelectorAll('video,audio');
    if (cmd === 'pause') {
      ms.forEach(function (m) {
        if (!m.paused) {
          m.__mybp = 1;
          m.pause();
        }
      });
      return;
    }
    var done = false;
    ms.forEach(function (m) {
      if (m.__mybp) {
        m.__mybp = 0;
        done = true;
        play(m);
      }
    });
    if (!done && ms.length) play(ms[0]);
  };
})();
