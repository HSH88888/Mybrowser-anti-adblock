// 인스타그램 사진·영상 **전체 보이기** (2.0.66, 사용자 요청 — 스크린샷 45964).
// 릴스·게시물 영상이 칸을 꽉 채우느라(object-fit: cover) 위아래가 잘려 보였다 → 영상만 contain으로 통째로 보여 준다
// (칸보다 세로가 길면 양옆이, 가로가 길면 위아래가 빈다). 사진 격자(img)는 건드리지 않는다(돋보기 1:1은 ig_explore.js 몫).
// 예전부터 있던 ig_fit.js의 fixReelCss(펼친 화면 ≥736dp의 릴스만)와 겹쳐도 같은 값이라 해 없음.
// IgLayout이 __mybIgFull(true|false)로 부른다 — 끄면 style을 빼서 인스타 원래(꽉 채우기)로. HTML 문자열 없음(Trusted Types).
(function () {
  if (window.__mybIgFull) return;
  var ID = '__mybIgFull';
  window.__mybIgFull = function (on) {
    var el = document.getElementById(ID);
    if (!on) {
      if (el) el.remove();
      return;
    }
    if (el) return;
    var st = document.createElement('style');
    st.id = ID;
    st.textContent = 'video{object-fit:contain!important;}';
    (document.head || document.documentElement).appendChild(st);
  };
})();
