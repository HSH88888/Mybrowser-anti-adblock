// 네이버 검색 결과에서 AI 탭을 찾아 누름 (결과값: 누른 링크 또는 빈 값)
(function () {
  var as = document.querySelectorAll('a');
  for (var i = 0; i < as.length; i++) {
    var a = as[i];
    var t = (a.innerText || a.textContent || '').replace(/\s+/g, '');
    var r = a.getBoundingClientRect();
    if (/^AI(N|new|NEW)?$/.test(t) && r.width > 0 && r.top < 700) {
      var h = a.href || '';
      a.click();
      return h || 'clicked';
    }
  }
  return '';
})();
