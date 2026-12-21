// 읽어주기: 선택한 글자 가져오기 (결과값: 글자)
(function () {
  var s = window.getSelection ? String(window.getSelection()) : '';
  return s.trim();
})();
