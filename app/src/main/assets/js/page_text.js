// 읽어주기: 페이지 본문 글자 가져오기 (결과값: 글자)
(function () {
  var el = document.querySelector('article') || document.querySelector('main') || document.body;
  if (!el) return '';
  var t = (el.innerText || '')
    .replace(/[ \t]+/g, ' ')
    .replace(/\n\s*\n+/g, '\n')
    .trim();
  return t.slice(0, 30000);
})();
