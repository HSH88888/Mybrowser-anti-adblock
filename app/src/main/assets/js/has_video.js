// 화면에 보이는 영상이 있는지 (VideoControls.withVideo): 전체 페이지 모드(⛶) 제어창에서 비율·위치 조절을 보일지 정함.
// 결과(true/false)를 돌려주는 식 하나 — evaluateJavascript의 결과로 받음. 작은(80×60 미만)·화면 밖·숨긴 영상은 뺌.
(function () {
  var vs = document.querySelectorAll('video');
  for (var i = 0; i < vs.length; i++) {
    var r = vs[i].getBoundingClientRect();
    var w = Math.min(r.right, innerWidth) - Math.max(r.left, 0);
    var h = Math.min(r.bottom, innerHeight) - Math.max(r.top, 0);
    if (w >= 80 && h >= 60 && getComputedStyle(vs[i]).visibility !== 'hidden') return true;
  }
  return false;
})()
